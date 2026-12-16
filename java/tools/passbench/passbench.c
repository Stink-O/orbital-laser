// passbench: how long the card takes over a strike pass's GLSL, offscreen (EGL, no window), on the inputs Horizon's preview drew
// the same moment with: so the port's pass and the original's can be timed on the same pixels.
//
//   passbench DIR NN REPS OUT STAGE=FRAG [STAGE=FRAG]
//
// DIR/NN.* are one shot's inputs as tools/passbench's preview (Horizon's tools/preview with PB_DUMP=DIR) wrote them: the scene's
// colour (RGBA8, rows from the top) and reversed depth (f32), the Frame uniform (floats, std140 as the prelude's), mod_data's words
// and the size. STAGE is `half` (drawn into two RGBA16F pictures half the size, rounded up, as StrikeShader.ensureHalf), `join`
// (reads them as bindings 6 and 7) or `full`; FRAG a fragment shader in either form the port has one in: the generated .fsh
// (naga's GLSL, bindings named _group_0_binding_N_fs) or the game's GLSL for the driver (shaderc then SPIRV-Cross: the same names
// where SPIRV-Cross kept them). Textures are handed bottom row first, as a GL render target holds them (the passes flip their reads).
// mod_data is the port's texture (4096 words a row, the length in the first texel of a last row); the block atlas a 1x1 white texture
// and every sprite's rectangle the whole of it (the preview's own stand-in is one white layer). Prints each stage's card time, the
// median of REPS draws after 20 to warm the clocks, and writes the last stage's picture to OUT (a PPM, top row first; for `half`,
// its first picture as float RGBA OUT.f32 too; with PB_OUT32=1 the full-size picture is RGBA32F and written so too).
//   cc -O2 -o build/passbench tools/passbench/passbench.c -lEGL -lOpenGL -lm
// Through the card's gate ($ORBITAL_GATE, tools/nogate.sh), as every card job.
#define GL_GLEXT_PROTOTYPES 1
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GL/glcorearb.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#include <time.h>

static char *slurp(const char *path, long *len) {
	FILE *f = fopen(path, "rb");
	if (!f) { perror(path); exit(2); }
	fseek(f, 0, SEEK_END);
	long n = ftell(f);
	fseek(f, 0, SEEK_SET);
	char *s = malloc(n + 1);
	if (fread(s, 1, n, f) != (size_t) n) { perror(path); exit(2); }
	s[n] = 0;
	fclose(f);
	if (len) *len = n;
	return s;
}

static GLuint shader(GLenum type, const char *src, const char *what) {
	GLuint s = glCreateShader(type);
	glShaderSource(s, 1, &src, NULL);
	glCompileShader(s);
	GLint ok;
	glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
	if (!ok) {
		static char log[65536];
		glGetShaderInfoLog(s, sizeof log, NULL, log);
		fprintf(stderr, "%s: compile failed:\n%s\n", what, log);
		exit(1);
	}
	return s;
}

static GLuint tex2d(GLenum ifmt, int w, int h, GLenum fmt, GLenum type, const void *data, GLenum filter) {
	GLuint t;
	glGenTextures(1, &t);
	glBindTexture(GL_TEXTURE_2D, t);
	glTexImage2D(GL_TEXTURE_2D, 0, ifmt, w, h, 0, fmt, type, data);
	glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
	glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
	glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
	glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
	glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
	return t;
}

/** The binding number a sampler or block name stands for: `_group_0_binding_N_...`, or the game's own names. */
static int binding_of(const char *name) {
	const char *b = strstr(name, "binding_");
	if (b) return atoi(b + 8);
	if (strstr(name, "Frame_block")) return 4;
	return -1;
}

typedef struct { const char *stage; GLuint prog; } Stage;

int main(int argc, char **argv) {
	if (argc < 6) {
		fprintf(stderr, "passbench DIR NN REPS OUT STAGE=FRAG [STAGE=FRAG]\n");
		return 2;
	}
	const char *dir = argv[1];
	int nn = atoi(argv[2]), reps = atoi(argv[3]);
	const char *out = argv[4];
	char path[4096];
	snprintf(path, sizeof path, "%s/%02d.size", dir, nn);
	int w, h;
	char *sz = slurp(path, NULL);
	if (sscanf(sz, "%d %d", &w, &h) != 2) { fprintf(stderr, "bad size\n"); return 2; }
	int hw = (w + 1) / 2, hh = (h + 1) / 2;

	EGLDisplay dpy = eglGetDisplay(EGL_DEFAULT_DISPLAY);
	if (!eglInitialize(dpy, NULL, NULL)) { fprintf(stderr, "eglInitialize failed\n"); return 1; }
	eglBindAPI(EGL_OPENGL_API);
	EGLint cattr[] = {EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT, EGL_NONE};
	EGLConfig cfg;
	EGLint ncfg;
	eglChooseConfig(dpy, cattr, &cfg, 1, &ncfg);
	int cmaj = 3, cmin = 3;
	if (getenv("PB_CTX")) sscanf(getenv("PB_CTX"), "%d.%d", &cmaj, &cmin);
	EGLint ctxattr[] = {EGL_CONTEXT_MAJOR_VERSION, cmaj, EGL_CONTEXT_MINOR_VERSION, cmin, EGL_CONTEXT_OPENGL_PROFILE_MASK, EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT, EGL_NONE};
	EGLContext ctx = eglCreateContext(dpy, cfg, EGL_NO_CONTEXT, ctxattr);
	if (!ctx || !eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, ctx)) { fprintf(stderr, "no GL context\n"); return 1; }
	fprintf(stderr, "GL: %s / %s\n", glGetString(GL_RENDERER), glGetString(GL_VERSION));

	// ---- the inputs ----
	long n;
	snprintf(path, sizeof path, "%s/%02d.color", dir, nn);
	unsigned char *color = (unsigned char *) slurp(path, &n);
	snprintf(path, sizeof path, "%s/%02d.depth", dir, nn);
	float *depth = (float *) slurp(path, &n);
	snprintf(path, sizeof path, "%s/%02d.frame", dir, nn);
	long nframe;
	char *frame = slurp(path, &nframe);
	snprintf(path, sizeof path, "%s/%02d.words", dir, nn);
	long nwb;
	unsigned *words = (unsigned *) slurp(path, &nwb);
	long nw = nwb / 4;
	// (bottom row first)
	unsigned char *cflip = malloc((size_t) w * h * 4);
	float *dflip = malloc((size_t) w * h * 4);
	for (int y = 0; y < h; y++) {
		memcpy(cflip + (size_t) (h - 1 - y) * w * 4, color + (size_t) y * w * 4, (size_t) w * 4);
		memcpy(dflip + (size_t) (h - 1 - y) * w, depth + (size_t) y * w, (size_t) w * 4);
	}
	GLuint t_scene = tex2d(GL_RGBA8, w, h, GL_RGBA, GL_UNSIGNED_BYTE, cflip, GL_LINEAR);
	GLuint t_depth = tex2d(GL_DEPTH_COMPONENT32F, w, h, GL_DEPTH_COMPONENT, GL_FLOAT, dflip, GL_NEAREST);
	glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_NONE);
	int rows = (int) ((nw + 4095) / 4096);
	if (rows < 1) rows = 1;
	rows += 1;
	unsigned *dw = calloc((size_t) rows * 4096, 4);
	memcpy(dw, words, nw * 4);
	dw[(size_t) (rows - 1) * 4096] = (unsigned) nw;
	// (PB_SSBO=1: the words also as a storage buffer at binding 5, as Horizon hands them; for a pass made to read them so)
	if (getenv("PB_SSBO")) {
		GLuint sb;
		glGenBuffers(1, &sb);
		glBindBuffer(GL_SHADER_STORAGE_BUFFER, sb);
		glBufferData(GL_SHADER_STORAGE_BUFFER, nw * 4, words, GL_STATIC_DRAW);
		glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 5, sb);
	}
	GLuint t_data = tex2d(GL_R32UI, 4096, rows, GL_RED_INTEGER, GL_UNSIGNED_INT, dw, GL_NEAREST);
	unsigned char white[4] = {255, 255, 255, 255};
	GLuint t_atlas = tex2d(GL_RGBA8, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, white, GL_NEAREST);
	float *rects = malloc(1024 * 64 * 16);
	for (int i = 0; i < 1024 * 64; i++) {
		rects[i * 4] = 0.0f; rects[i * 4 + 1] = 0.0f; rects[i * 4 + 2] = 1.0f; rects[i * 4 + 3] = 1.0f;
	}
	rects[0] = 1.0f; // (texel 0: the atlas's mip levels)
	GLuint t_rects = tex2d(GL_RGBA32F, 1024, 64, GL_RGBA, GL_FLOAT, rects, GL_NEAREST);
	GLuint ubo;
	glGenBuffers(1, &ubo);
	glBindBuffer(GL_UNIFORM_BUFFER, ubo);
	glBufferData(GL_UNIFORM_BUFFER, nframe < 4096 ? 4096 : nframe, NULL, GL_STATIC_DRAW);
	glBufferSubData(GL_UNIFORM_BUFFER, 0, nframe, frame);
	GLuint t_half0 = tex2d(GL_RGBA16F, hw, hh, GL_RGBA, GL_FLOAT, NULL, GL_NEAREST);
	GLuint t_half1 = tex2d(GL_RGBA16F, hw, hh, GL_RGBA, GL_FLOAT, NULL, GL_NEAREST);
	// (PB_OUT32=1: the full-size picture as float RGBA, written whole to OUT.f32 too: a check shader's numbers, not a picture)
	GLuint t_out = getenv("PB_OUT32") ? tex2d(GL_RGBA32F, w, h, GL_RGBA, GL_FLOAT, NULL, GL_NEAREST) : tex2d(GL_RGBA8, w, h, GL_RGBA, GL_UNSIGNED_BYTE, NULL, GL_NEAREST);
	GLuint fb_half, fb_full;
	glGenFramebuffers(1, &fb_half);
	glBindFramebuffer(GL_FRAMEBUFFER, fb_half);
	glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, t_half0, 0);
	glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT1, GL_TEXTURE_2D, t_half1, 0);
	GLenum bufs2[2] = {GL_COLOR_ATTACHMENT0, GL_COLOR_ATTACHMENT1};
	glDrawBuffers(2, bufs2);
	glGenFramebuffers(1, &fb_full);
	glBindFramebuffer(GL_FRAMEBUFFER, fb_full);
	glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, t_out, 0);
	GLuint vao;
	glGenVertexArrays(1, &vao);
	glBindVertexArray(vao);

	// ---- the stages ----
	int nst = argc - 5;
	Stage st[4];
	for (int i = 0; i < nst && i < 4; i++) {
		char *eq = strchr(argv[5 + i], '=');
		if (!eq) { fprintf(stderr, "STAGE=FRAG\n"); return 2; }
		*eq = 0;
		st[i].stage = argv[5 + i];
		char *fs = slurp(eq + 1, NULL);
		// (the fragment's input, by its declaration: the vertex shader hands the uv by the same name and location)
		char in_name[256] = "_vs2fs_location0";
		const char *p = fs;
		while ((p = strstr(p, "in vec2 ")) != NULL) {
			if (p == fs || p[-1] == '\n' || p[-1] == ' ' || p[-1] == ')') {
				sscanf(p + 8, "%255[A-Za-z0-9_]", in_name);
				break;
			}
			p += 8;
		}
		char vs[2048];
		snprintf(vs, sizeof vs,
			"#version 330\n#extension GL_ARB_separate_shader_objects : require\n"
			"layout(location = 0) out vec2 %s;\n"
			"void main() {\n"
			"    vec2 uv = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));\n"
			"    gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);\n"
			"    %s = vec2(uv.x, 1.0 - uv.y);\n"
			"}\n", in_name, in_name);
		GLuint prog = glCreateProgram();
		int spirv = strstr(eq + 1, ".spv") != NULL;
		if (spirv) {
			// (PB: FRAG a SPIR-V module for OpenGL (ARB_gl_spirv), its vertex shader beside it as FRAG.vert.spv; bindings and
			// locations explicit in it)
			char vp[4096];
			snprintf(vp, sizeof vp, "%s", eq + 1);
			strcpy(strstr(vp, ".spv"), ".vert.spv");
			const char *files[2] = {vp, eq + 1};
			GLenum types[2] = {GL_VERTEX_SHADER, GL_FRAGMENT_SHADER};
			for (int k = 0; k < 2; k++) {
				long bl;
				char *bin = slurp(files[k], &bl);
				GLuint sh = glCreateShader(types[k]);
				glShaderBinary(1, &sh, GL_SHADER_BINARY_FORMAT_SPIR_V_ARB, bin, (GLsizei) bl);
				PFNGLSPECIALIZESHADERPROC spec = (PFNGLSPECIALIZESHADERPROC) eglGetProcAddress("glSpecializeShader");
				if (!spec) { fprintf(stderr, "no glSpecializeShader (PB_CTX=4.6)\n"); exit(1); }
				spec(sh, "main", 0, NULL, NULL);
				GLint ok;
				glGetShaderiv(sh, GL_COMPILE_STATUS, &ok);
				if (!ok) {
					static char log[65536];
					glGetShaderInfoLog(sh, sizeof log, NULL, log);
					fprintf(stderr, "%s: SPIR-V failed:\n%s\n", files[k], log);
					exit(1);
				}
				glAttachShader(prog, sh);
			}
		} else {
		glAttachShader(prog, shader(GL_VERTEX_SHADER, vs, "vertex"));
		glAttachShader(prog, shader(GL_FRAGMENT_SHADER, fs, eq + 1));
		}
		glLinkProgram(prog);
		GLint ok;
		glGetProgramiv(prog, GL_LINK_STATUS, &ok);
		if (!ok) {
			static char log[65536];
			glGetProgramInfoLog(prog, sizeof log, NULL, log);
			fprintf(stderr, "link failed:\n%s\n", log);
			return 1;
		}
		glUseProgram(prog);
		// (the samplers to texture units by binding; the frame's block to binding 4)
		GLint nu = 0;
		if (!spirv) glGetProgramiv(prog, GL_ACTIVE_UNIFORMS, &nu);
		for (GLint u = 0; u < nu; u++) {
			char name[256];
			GLint size;
			GLenum type;
			glGetActiveUniform(prog, u, sizeof name, NULL, &size, &type, name);
			int b = binding_of(name);
			if (b >= 0 && (type == GL_SAMPLER_2D || type == GL_UNSIGNED_INT_SAMPLER_2D)) {
				glUniform1i(glGetUniformLocation(prog, name), b);
			} else if (type == GL_SAMPLER_2D || type == GL_UNSIGNED_INT_SAMPLER_2D) {
				fprintf(stderr, "a sampler of no known binding: %s\n", name);
				return 1;
			}
		}
		GLint nb = 0;
		if (!spirv) glGetProgramiv(prog, GL_ACTIVE_UNIFORM_BLOCKS, &nb);
		for (GLint u = 0; u < nb; u++) {
			char name[256];
			glGetActiveUniformBlockName(prog, u, sizeof name, NULL, name);
			glUniformBlockBinding(prog, u, 4);
		}
		// (PB_VIA_BINARY=1: the program handed over as the driver's binary and loaded into a new one, as the game takes programs from
		// its builder process (GlPrograms): what the driver does at that program's first draw is then what the game meets)
		if (getenv("PB_VIA_BINARY")) {
			if (getenv("PB_WARM_BEFORE_BINARY")) {
				// (one draw first, into a target of the stage's own formats, before the binary is taken)
				int half0 = strcmp(st[i].stage, "half") == 0;
				glBindFramebuffer(GL_FRAMEBUFFER, half0 ? fb_half : fb_full);
				glViewport(0, 0, 1, 1);
				glDrawArrays(GL_TRIANGLES, 0, 3);
				glFinish();
			}
			GLint blen = 0;
			glGetProgramiv(prog, GL_PROGRAM_BINARY_LENGTH, &blen);
			void *bb = malloc(blen);
			GLenum bf;
			glGetProgramBinary(prog, blen, NULL, &bf, bb);
			GLuint p2 = glCreateProgram();
			glProgramBinary(p2, bf, bb, blen);
			GLint ok2;
			glGetProgramiv(p2, GL_LINK_STATUS, &ok2);
			if (!ok2) { fprintf(stderr, "program binary refused\n"); return 1; }
			glDeleteProgram(prog);
			prog = p2;
			glUseProgram(prog);
			// (the bindings again: a binary keeps the program, not the units set on it)
			GLint nu2 = 0;
			glGetProgramiv(prog, GL_ACTIVE_UNIFORMS, &nu2);
			for (GLint u = 0; u < nu2; u++) {
				char name[256]; GLint size; GLenum type;
				glGetActiveUniform(prog, u, sizeof name, NULL, &size, &type, name);
				int b = binding_of(name);
				if (b >= 0 && (type == GL_SAMPLER_2D || type == GL_UNSIGNED_INT_SAMPLER_2D)) glUniform1i(glGetUniformLocation(prog, name), b);
			}
			GLint nb2 = 0;
			glGetProgramiv(prog, GL_ACTIVE_UNIFORM_BLOCKS, &nb2);
			for (GLint u = 0; u < nb2; u++) glUniformBlockBinding(prog, u, 4);
		}
		st[i].prog = prog;
		// (PB_BINARY=PREFIX: the driver's program binary of each stage, PREFIX.STAGE.bin, for reading what its compiler made of it)
		if (getenv("PB_BINARY")) {
			GLint len = 0;
			glGetProgramiv(prog, GL_PROGRAM_BINARY_LENGTH, &len);
			void *bin = malloc(len > 0 ? len : 1);
			GLenum fmt;
			glGetProgramBinary(prog, len, NULL, &fmt, bin);
			char bp[4096];
			snprintf(bp, sizeof bp, "%s.%s.bin", getenv("PB_BINARY"), st[i].stage);
			FILE *bf = fopen(bp, "wb");
			fwrite(bin, 1, len, bf);
			fclose(bf);
		}
	}
	// texture units = bindings
	GLuint unit_tex[11] = {t_scene, t_depth, 0, 0, 0, t_data, t_half0, t_half1, t_atlas, 0, t_rects};
	for (int b = 0; b < 11; b++) {
		if (!unit_tex[b]) continue;
		glActiveTexture(GL_TEXTURE0 + b);
		glBindTexture(GL_TEXTURE_2D, unit_tex[b]);
	}
	glBindBufferBase(GL_UNIFORM_BUFFER, 4, ubo);
	glDisable(GL_DEPTH_TEST);
	glDisable(GL_BLEND);

	// (the first draw of each stage, by the wall clock: what the driver still does to a linked program at its first use)
	for (int i = 0; i < nst; i++) {
		int half = strcmp(st[i].stage, "half") == 0;
		glBindFramebuffer(GL_FRAMEBUFFER, half ? fb_half : fb_full);
		glViewport(0, 0, half ? hw : w, half ? hh : h);
		glUseProgram(st[i].prog);
		glFinish();
		struct timespec a, b;
		clock_gettime(CLOCK_MONOTONIC, &a);
		glDrawArrays(GL_TRIANGLES, 0, 3);
		glFinish();
		clock_gettime(CLOCK_MONOTONIC, &b);
		printf("%s first draw: %.0f ms\n", st[i].stage, (b.tv_sec - a.tv_sec) * 1e3 + (b.tv_nsec - a.tv_nsec) / 1e6);
	}
	GLuint q[8];
	glGenQueries(8, q);
	double *ms = calloc((size_t) (reps + 20) * nst, sizeof(double));
	for (int r = 0; r < reps + 20; r++) {
		for (int i = 0; i < nst; i++) {
			int half = strcmp(st[i].stage, "half") == 0;
			// (a stage reading the half pictures has them unbound as targets: units 6, 7 stay bound for the join only)
			glBindFramebuffer(GL_FRAMEBUFFER, half ? fb_half : fb_full);
			glViewport(0, 0, half ? hw : w, half ? hh : h);
			glUseProgram(st[i].prog);
			glBeginQuery(GL_TIME_ELAPSED, q[i]);
			glDrawArrays(GL_TRIANGLES, 0, 3);
			glEndQuery(GL_TIME_ELAPSED);
		}
		for (int i = 0; i < nst; i++) {
			GLuint64 ns;
			glGetQueryObjectui64v(q[i], GL_QUERY_RESULT, &ns);
			ms[(size_t) r * nst + i] = ns / 1e6;
		}
	}
	for (int i = 0; i < nst; i++) {
		double *v = malloc(reps * sizeof(double));
		for (int r = 0; r < reps; r++) v[r] = ms[(size_t) (r + 20) * nst + i];
		for (int a = 0; a < reps; a++)
			for (int b = a + 1; b < reps; b++)
				if (v[b] < v[a]) { double t = v[a]; v[a] = v[b]; v[b] = t; }
		printf("%s: %.2f ms (median of %d; min %.2f, max %.2f)\n", st[i].stage, v[reps / 2], reps, v[0], v[reps - 1]);
	}
	// ---- the picture ----
	int last_half = strcmp(st[nst - 1].stage, "half") == 0;
	int ow = last_half ? hw : w, oh = last_half ? hh : h;
	float *px = malloc((size_t) ow * oh * 16);
	glBindFramebuffer(GL_FRAMEBUFFER, last_half ? fb_half : fb_full);
	glReadBuffer(GL_COLOR_ATTACHMENT0);
	glReadPixels(0, 0, ow, oh, GL_RGBA, GL_FLOAT, px);
	FILE *f = fopen(out, "wb");
	fprintf(f, "P6\n%d %d\n255\n", ow, oh);
	for (int y = oh - 1; y >= 0; y--)
		for (int x = 0; x < ow; x++)
			for (int c = 0; c < 3; c++) {
				float v = px[((size_t) y * ow + x) * 4 + c];
				v = v < 0 ? 0 : v > 1 ? 1 : v;
				fputc((int) (v * 255.0f + 0.5f), f);
			}
	fclose(f);
	if (last_half || getenv("PB_OUT32")) {
		char fp[4096];
		snprintf(fp, sizeof fp, "%s.f32", out);
		FILE *g = fopen(fp, "wb");
		for (int y = oh - 1; y >= 0; y--) fwrite(px + (size_t) y * ow * 4, 16, ow, g);
		fclose(g);
	}
	return 0;
}
