// warpbench: how long the card takes over a world warp's vertex shader, on its own, offscreen (EGL, no window).
//
//   warpbench WARP_VERTEX.glsl PARAMS N RADIUS [FOG_REACH] [REPS]
//
// WARP_VERTEX.glsl is a warp's generated vertex GLSL (common/src/client/resources/assets/orbitallaser/shaders/warp/NAME_vertex.glsl, or a
// variant of it); it is joined to a minimal vertex shader as WarpShaders joins it to the terrain's (the OrbitalWarp block, `orbFog`,
// `warp_section` the 16-block cell the vertex is in) and drawn as N points spread over a square RADIUS blocks round the camera,
// 40 to 0 blocks under it, none of them reaching the picture (no pixel work). PARAMS is a text file of 24 numbers: orbWarp[0..5]
// as the game hands them (the 16 mod params, the camera, its fraction). Prints the card's time a draw (the median of REPS) and per
// vertex. Through the card's gate ($ORBITAL_GATE, tools/nogate.sh), as every card job.
//   cc -O2 -o build/warpbench tools/warpbench/warpbench.c -lEGL -lm
#define EGL_EGLEXT_PROTOTYPES
#include <EGL/egl.h>
#include <EGL/eglext.h>
#define GL_GLEXT_PROTOTYPES
#include <GL/glcorearb.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>

#define F(type, name) static type name;
#define GLFUNCS \
	F(PFNGLCREATESHADERPROC, pglCreateShader) F(PFNGLSHADERSOURCEPROC, pglShaderSource) F(PFNGLCOMPILESHADERPROC, pglCompileShader) \
	F(PFNGLGETSHADERIVPROC, pglGetShaderiv) F(PFNGLGETSHADERINFOLOGPROC, pglGetShaderInfoLog) F(PFNGLCREATEPROGRAMPROC, pglCreateProgram) \
	F(PFNGLATTACHSHADERPROC, pglAttachShader) F(PFNGLLINKPROGRAMPROC, pglLinkProgram) F(PFNGLGETPROGRAMIVPROC, pglGetProgramiv) \
	F(PFNGLGETPROGRAMINFOLOGPROC, pglGetProgramInfoLog) F(PFNGLUSEPROGRAMPROC, pglUseProgram) F(PFNGLGENBUFFERSPROC, pglGenBuffers) \
	F(PFNGLBINDBUFFERPROC, pglBindBuffer) F(PFNGLBUFFERDATAPROC, pglBufferData) F(PFNGLGENVERTEXARRAYSPROC, pglGenVertexArrays) \
	F(PFNGLBINDVERTEXARRAYPROC, pglBindVertexArray) F(PFNGLENABLEVERTEXATTRIBARRAYPROC, pglEnableVertexAttribArray) \
	F(PFNGLVERTEXATTRIBPOINTERPROC, pglVertexAttribPointer) F(PFNGLGETUNIFORMBLOCKINDEXPROC, pglGetUniformBlockIndex) \
	F(PFNGLUNIFORMBLOCKBINDINGPROC, pglUniformBlockBinding) F(PFNGLBINDBUFFERBASEPROC, pglBindBufferBase) \
	F(PFNGLGETUNIFORMLOCATIONPROC, pglGetUniformLocation) F(PFNGLUNIFORM4FPROC, pglUniform4f) F(PFNGLUNIFORM1FPROC, pglUniform1f) \
	F(PFNGLGENQUERIESPROC, pglGenQueries) F(PFNGLBEGINQUERYPROC, pglBeginQuery) F(PFNGLENDQUERYPROC, pglEndQuery) \
	F(PFNGLGETQUERYOBJECTUI64VPROC, pglGetQueryObjectui64v) F(PFNGLDRAWARRAYSPROC, pglDrawArrays) F(PFNGLGENFRAMEBUFFERSPROC, pglGenFramebuffers) \
	F(PFNGLBINDFRAMEBUFFERPROC, pglBindFramebuffer) F(PFNGLGENRENDERBUFFERSPROC, pglGenRenderbuffers) \
	F(PFNGLBINDRENDERBUFFERPROC, pglBindRenderbuffer) F(PFNGLRENDERBUFFERSTORAGEPROC, pglRenderbufferStorage) \
	F(PFNGLFRAMEBUFFERRENDERBUFFERPROC, pglFramebufferRenderbuffer) F(PFNGLVIEWPORTPROC, pglViewport) F(PFNGLFINISHPROC, pglFinish) \
	F(PFNGLGETSTRINGPROC, pglGetString) F(PFNGLTRANSFORMFEEDBACKVARYINGSPROC, pglTransformFeedbackVaryings) \
	F(PFNGLBINDBUFFERRANGEPROC, pglBindBufferRange) F(PFNGLBEGINTRANSFORMFEEDBACKPROC, pglBeginTransformFeedback) \
	F(PFNGLENDTRANSFORMFEEDBACKPROC, pglEndTransformFeedback) F(PFNGLENABLEPROC, pglEnable) F(PFNGLDISABLEPROC, pglDisable) \
	F(PFNGLGETBUFFERSUBDATAPROC, pglGetBufferSubData)
GLFUNCS
#undef F

static char *slurp(const char *path) {
	FILE *f = fopen(path, "rb");
	if (!f) { perror(path); exit(2); }
	fseek(f, 0, SEEK_END);
	long n = ftell(f);
	fseek(f, 0, SEEK_SET);
	char *s = malloc(n + 1);
	if (fread(s, 1, n, f) != (size_t) n) { perror(path); exit(2); }
	s[n] = 0;
	fclose(f);
	return s;
}

static GLuint shader(GLenum type, const char *src) {
	GLuint s = pglCreateShader(type);
	pglShaderSource(s, 1, &src, NULL);
	pglCompileShader(s);
	GLint ok;
	pglGetShaderiv(s, GL_COMPILE_STATUS, &ok);
	if (!ok) {
		static char log[65536];
		pglGetShaderInfoLog(s, sizeof log, NULL, log);
		fprintf(stderr, "compile failed:\n%s\n", log);
		exit(1);
	}
	return s;
}

static const char *HEAD =
	"#version 330 core\n"
	"layout(location = 0) in vec3 aPos;\n"
	"layout(std140) uniform OrbitalWarp {\n"
	"    vec4 orbWarp[6];\n"
	"    vec4 orbSky;\n"
	"    vec4 orbSun;\n"
	"    mat4 orbViewProj;\n"
	"    vec4 orbWarpData[64];\n"
	"    vec4 orbCopyNow;\n"
	"};\n"
	"uniform vec4 orbFogU;\n"
	"uniform float uScale;\n"
	"#define orbFog orbFogU\n";
static const char *TAIL =
	"out vec3 vTint;\n"
	"out vec3 vPos;\n"
	"void main() {\n"
	"    warp_section = floor(aPos / 16.0) * 16.0;\n"
	"    Warped w = world_warp(aPos, 0u);\n"
	"    vTint = w.tint;\n"
	"    vPos = w.pos;\n"
	"    gl_Position = vec4((w.pos.xz + w.pos.yy + w.tint.xy) * uScale, 0.5, 1.0);\n"
	"}\n";
static const char *FRAG = "#version 330 core\nin vec3 vTint;\nout vec4 c;\nvoid main() { c = vec4(vTint, 1.0); }\n";

int main(int argc, char **argv) {
	if (argc < 5) {
		fprintf(stderr, "warpbench WARP_VERTEX.glsl PARAMS N RADIUS [FOG_REACH] [REPS]\n");
		return 2;
	}
	long n = atol(argv[3]);
	float radius = atof(argv[4]);
	float reach = argc > 5 ? atof(argv[5]) : 4096.0f;
	int reps = argc > 6 ? atoi(argv[6]) : 9;
	float params[24] = {0};
	FILE *pf = fopen(argv[2], "r");
	if (!pf) { perror(argv[2]); return 2; }
	for (int i = 0; i < 24; i++) {
		if (fscanf(pf, "%f", &params[i]) != 1) { fprintf(stderr, "PARAMS: 24 numbers\n"); return 2; }
	}
	fclose(pf);

	PFNEGLQUERYDEVICESEXTPROC queryDevices = (PFNEGLQUERYDEVICESEXTPROC) eglGetProcAddress("eglQueryDevicesEXT");
	PFNEGLGETPLATFORMDISPLAYEXTPROC platformDisplay = (PFNEGLGETPLATFORMDISPLAYEXTPROC) eglGetProcAddress("eglGetPlatformDisplayEXT");
	EGLDeviceEXT devs[8];
	EGLint ndev = 0;
	if (!queryDevices || !queryDevices(8, devs, &ndev) || ndev == 0) { fprintf(stderr, "no EGL device\n"); return 1; }
	EGLDisplay dpy = EGL_NO_DISPLAY;
	for (int i = 0; i < ndev && dpy == EGL_NO_DISPLAY; i++) {
		EGLDisplay d = platformDisplay(EGL_PLATFORM_DEVICE_EXT, devs[i], NULL);
		EGLint ma, mi;
		if (d != EGL_NO_DISPLAY && eglInitialize(d, &ma, &mi)) {
			const char *vendor = eglQueryString(d, EGL_VENDOR);
			if (vendor && strstr(vendor, "NVIDIA")) {
				dpy = d;
			}
		}
	}
	if (dpy == EGL_NO_DISPLAY) { fprintf(stderr, "no NVIDIA EGL display\n"); return 1; }
	eglBindAPI(EGL_OPENGL_API);
	EGLint cattr[] = {EGL_CONTEXT_MAJOR_VERSION, 4, EGL_CONTEXT_MINOR_VERSION, 5, EGL_CONTEXT_OPENGL_PROFILE_MASK, EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT, EGL_NONE};
	EGLConfig cfg;
	EGLint ncfg;
	EGLint fattr[] = {EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT, EGL_NONE};
	if (!eglChooseConfig(dpy, fattr, &cfg, 1, &ncfg) || ncfg == 0) { fprintf(stderr, "no EGL config\n"); return 1; }
	EGLContext ctx = eglCreateContext(dpy, cfg, EGL_NO_CONTEXT, cattr);
	if (ctx == EGL_NO_CONTEXT || !eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, ctx)) { fprintf(stderr, "no GL context\n"); return 1; }
#define F(type, name) name = (type) eglGetProcAddress(#name + 1);
	GLFUNCS
#undef F

	char *warp = slurp(argv[1]);
	size_t len = strlen(HEAD) + strlen(warp) + strlen(TAIL) + 1;
	char *vs = malloc(len);
	snprintf(vs, len, "%s%s%s", HEAD, warp, TAIL);
	GLuint prog = pglCreateProgram();
	pglAttachShader(prog, shader(GL_VERTEX_SHADER, vs));
	pglAttachShader(prog, shader(GL_FRAGMENT_SHADER, FRAG));
	const char *dump = getenv("WB_DUMP");
	if (dump) {
		const char *vary[] = {"vPos", "vTint"};
		pglTransformFeedbackVaryings(prog, 2, vary, GL_INTERLEAVED_ATTRIBS);
	}
	pglLinkProgram(prog);
	GLint ok;
	pglGetProgramiv(prog, GL_LINK_STATUS, &ok);
	if (!ok) { static char log[65536]; pglGetProgramInfoLog(prog, sizeof log, NULL, log); fprintf(stderr, "link failed:\n%s\n", log); return 1; }
	pglUseProgram(prog);

	// (the OrbitalWarp block, std140: 6 + 1 + 1 + 4 + 64 + 1 vec4s)
	float block[77 * 4];
	memset(block, 0, sizeof block);
	memcpy(block, params, sizeof params);
	const char *datafile = getenv("WB_DATA");
	if (datafile) {
		// (warp_data: up to 256 numbers, from vec4 12 of the block)
		FILE *df = fopen(datafile, "r");
		if (!df) { perror(datafile); return 2; }
		for (int i = 0; i < 256 && fscanf(df, "%f", &block[12 * 4 + i]) == 1; i++) {}
		fclose(df);
	}
	block[6 * 4 + 0] = 0.47f; block[6 * 4 + 1] = 0.65f; block[6 * 4 + 2] = 1.0f; block[6 * 4 + 3] = 1.0f;
	block[7 * 4 + 0] = 0.7f; block[7 * 4 + 1] = 0.7f; block[7 * 4 + 3] = 0.8f;
	GLuint ubo;
	pglGenBuffers(1, &ubo);
	pglBindBuffer(GL_UNIFORM_BUFFER, ubo);
	pglBufferData(GL_UNIFORM_BUFFER, sizeof block, block, GL_STATIC_DRAW);
	GLuint bi = pglGetUniformBlockIndex(prog, "OrbitalWarp");
	pglUniformBlockBinding(prog, bi, 0);
	pglBindBufferBase(GL_UNIFORM_BUFFER, 0, ubo);
	pglUniform4f(pglGetUniformLocation(prog, "orbFogU"), 0.0f, reach, 0.0f, reach);
	pglUniform1f(pglGetUniformLocation(prog, "uScale"), 1000.0f);

	// (the points: a jittered grid over the square, under the camera as land is; WB_Y="LO HI" spreads them over LO to HI blocks
	// from the camera's height instead of -40 to 0, and WB_CENTER="X Z" centres the square there, from the camera)
	float ylo = -40.0f, yhi = 0.0f, ox = 0.0f, oz = 0.0f;
	const char *yr = getenv("WB_Y");
	if (yr && sscanf(yr, "%f %f", &ylo, &yhi) != 2) { fprintf(stderr, "WB_Y: two numbers\n"); return 2; }
	const char *ctr = getenv("WB_CENTER");
	if (ctr && sscanf(ctr, "%f %f", &ox, &oz) != 2) { fprintf(stderr, "WB_CENTER: two numbers\n"); return 2; }
	float *pts = malloc(sizeof(float) * 3 * n);
	long side = (long) ceil(sqrt((double) n));
	unsigned s = 12345u;
	for (long i = 0; i < n; i++) {
		s = s * 1664525u + 1013904223u;
		float j = (s >> 8) / 16777216.0f;
		float jy = 0.0f;
		if (yr) {
			s = s * 1664525u + 1013904223u;
			jy = (s >> 8) / 16777216.0f;
		}
		pts[3 * i + 0] = ox + ((i % side) + j) / side * 2.0f * radius - radius;
		pts[3 * i + 2] = oz + ((i / side) + 0.5f) / side * 2.0f * radius - radius;
		pts[3 * i + 1] = yr ? ylo + (yhi - ylo) * jy : -40.0f * j;
	}
	if (getenv("WB_POINTS")) {
		// (the points themselves, for checking against the warped ones: 3 floats each)
		FILE *o = fopen(getenv("WB_POINTS"), "wb");
		fwrite(pts, sizeof(float), 3 * n, o);
		fclose(o);
	}
	GLuint vao, vbo;
	pglGenVertexArrays(1, &vao);
	pglBindVertexArray(vao);
	pglGenBuffers(1, &vbo);
	pglBindBuffer(GL_ARRAY_BUFFER, vbo);
	pglBufferData(GL_ARRAY_BUFFER, sizeof(float) * 3 * n, pts, GL_STATIC_DRAW);
	pglEnableVertexAttribArray(0);
	pglVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, 12, 0);

	GLuint fbo, rb;
	pglGenFramebuffers(1, &fbo);
	pglBindFramebuffer(GL_FRAMEBUFFER, fbo);
	pglGenRenderbuffers(1, &rb);
	pglBindRenderbuffer(GL_RENDERBUFFER, rb);
	pglRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA8, 4, 4);
	pglFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, rb);
	pglViewport(0, 0, 4, 4);

	if (dump) {
		// (every vertex's warped position and tint, for comparing two variants: no timing)
		GLuint tf;
		pglGenBuffers(1, &tf);
		pglBindBuffer(GL_TRANSFORM_FEEDBACK_BUFFER, tf);
		pglBufferData(GL_TRANSFORM_FEEDBACK_BUFFER, sizeof(float) * 6 * n, NULL, GL_STATIC_READ);
		pglBindBufferRange(GL_TRANSFORM_FEEDBACK_BUFFER, 0, tf, 0, sizeof(float) * 6 * n);
		pglEnable(GL_RASTERIZER_DISCARD);
		pglBeginTransformFeedback(GL_POINTS);
		pglDrawArrays(GL_POINTS, 0, (GLsizei) n);
		pglEndTransformFeedback();
		pglDisable(GL_RASTERIZER_DISCARD);
		float *outv = malloc(sizeof(float) * 6 * n);
		pglGetBufferSubData(GL_TRANSFORM_FEEDBACK_BUFFER, 0, sizeof(float) * 6 * n, outv);
		FILE *o = fopen(dump, "wb");
		fwrite(outv, sizeof(float), 6 * n, o);
		fclose(o);
		printf("dumped %ld vertices to %s\n", n, dump);
		// (WB_LIST: a file of lines "PARAMS DATA DUMP", each moment dumped in turn with the one program: one compile for all)
		const char *list = getenv("WB_LIST");
		FILE *lf = list ? fopen(list, "r") : NULL;
		char pp[1024], dp[1024], op[1024];
		while (lf && fscanf(lf, "%1023s %1023s %1023s", pp, dp, op) == 3) {
			memset(block, 0, sizeof block);
			FILE *f = fopen(pp, "r");
			if (!f) { perror(pp); return 2; }
			for (int i = 0; i < 24; i++) {
				if (fscanf(f, "%f", &block[i]) != 1) { fprintf(stderr, "%s: 24 numbers\n", pp); return 2; }
			}
			fclose(f);
			f = fopen(dp, "r");
			if (!f) { perror(dp); return 2; }
			for (int i = 0; i < 256 && fscanf(f, "%f", &block[12 * 4 + i]) == 1; i++) {}
			fclose(f);
			block[6 * 4 + 0] = 0.47f; block[6 * 4 + 1] = 0.65f; block[6 * 4 + 2] = 1.0f; block[6 * 4 + 3] = 1.0f;
			block[7 * 4 + 0] = 0.7f; block[7 * 4 + 1] = 0.7f; block[7 * 4 + 3] = 0.8f;
			pglBindBuffer(GL_UNIFORM_BUFFER, ubo);
			pglBufferData(GL_UNIFORM_BUFFER, sizeof block, block, GL_STATIC_DRAW);
			pglEnable(GL_RASTERIZER_DISCARD);
			pglBeginTransformFeedback(GL_POINTS);
			pglDrawArrays(GL_POINTS, 0, (GLsizei) n);
			pglEndTransformFeedback();
			pglDisable(GL_RASTERIZER_DISCARD);
			pglGetBufferSubData(GL_TRANSFORM_FEEDBACK_BUFFER, 0, sizeof(float) * 6 * n, outv);
			o = fopen(op, "wb");
			fwrite(outv, sizeof(float), 6 * n, o);
			fclose(o);
			printf("dumped %ld vertices to %s\n", n, op);
		}
		if (lf) fclose(lf);
		return 0;
	}
	GLuint q;
	pglGenQueries(1, &q);
	double ms[64];
	if (reps > 64) reps = 64;
	pglDrawArrays(GL_POINTS, 0, (GLsizei) n); // (warm)
	pglFinish();
	for (int r = 0; r < reps; r++) {
		pglBeginQuery(GL_TIME_ELAPSED, q);
		pglDrawArrays(GL_POINTS, 0, (GLsizei) n);
		pglEndQuery(GL_TIME_ELAPSED);
		GLuint64 ns = 0;
		pglGetQueryObjectui64v(q, GL_QUERY_RESULT, &ns);
		ms[r] = ns / 1e6;
	}
	for (int a = 0; a < reps; a++)
		for (int b = a + 1; b < reps; b++)
			if (ms[b] < ms[a]) { double t = ms[a]; ms[a] = ms[b]; ms[b] = t; }
	double med = ms[reps / 2];
	printf("%s t=%.2f n=%ld radius=%.0f: %.3f ms a draw (min %.3f), %.2f ns a vertex\n", argv[1], params[3], n, radius, med, ms[0], med * 1e6 / n);
	return 0;
}
