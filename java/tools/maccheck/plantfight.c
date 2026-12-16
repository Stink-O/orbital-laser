// plantfight [OUT.ppm]: the mechanism of the grass that "z-fights with itself", on Mesa's software renderer (llvmpipe: no graphics card), offscreen.
//
// The game's meshes draw a crossed plant (short grass, flowers, wheat) as two quads in each plane, one facing each way, and leave the
// choice to the pipeline's back-face culling. The world warp's pipelines used to draw every face from both sides (`cull` off): the two quads
// then sit at the same depth within a rounding or two and fight for every pixel, each with its texture the other way round.
//
// This draws 400 such pairs (the vanilla terrain shader's depth state: reversed depth, GL_GEQUAL, depth written; the game's own coordinates,
// a perspective camera 5 blocks off and 3 over them) with culling off and with it on, the front quad's texture red-and-white stripes
// and the back quad's the same stripes mirrored (so where they swap, the pixel changes) and prints how many pixels of the plants differ
// between the two pictures, and between a picture and one from an eye a sixty-fourth of a block along (a still eye repeats a z-fight
// picture for picture, a moving one does not). The PPM has the two pictures side by side (culling off | on).
// llvmpipe is not the card (which decides its own rounding): this shows that opposite quads of one plane fight and the culling ends it,
// and the real client's pictures (tools/zfight.py) show it on the card.
//
//   cc -O2 -o plantfight tools/maccheck/plantfight.c -lEGL -lOpenGL -lm
#define GL_GLEXT_PROTOTYPES 1
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GL/glcorearb.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define W 640
#define H 360
#define N 400

static const char *VS =
	"#version 330 core\n"
	"layout(location = 0) in vec3 pos;\n"
	"layout(location = 1) in vec2 uv;\n"
	"uniform mat4 proj;\n"
	"uniform vec3 eye;\n"
	"out vec2 tex;\n"
	"void main() {\n"
	"    gl_Position = proj * vec4(pos - eye, 1.0);\n"
	"    tex = uv;\n"
	"}\n";
// (green stripes on the quad drawn from the front, magenta on the back's: told apart by gl_FrontFacing, as a warp's pixels tell them)
static const char *FS =
	"#version 330 core\n"
	"in vec2 tex;\n"
	"out vec4 color;\n"
	"void main() {\n"
	"    float s = 0.55 + 0.45 * step(0.5, fract(tex.x * 4.0));\n"
	"    color = gl_FrontFacing ? vec4(0.1, s, 0.1, 1.0) : vec4(s, 0.1, s, 1.0);\n"
	"}\n";

static GLuint shader(GLenum type, const char *src) {
	GLuint s = glCreateShader(type);
	glShaderSource(s, 1, &src, NULL);
	glCompileShader(s);
	GLint ok;
	glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
	if (!ok) { char log[2048]; glGetShaderInfoLog(s, sizeof log, NULL, log); fprintf(stderr, "%s\n", log); exit(2); }
	return s;
}

// reversed-Z perspective, as the game's: depth 1 at the near plane, 0 at the far, 90 degrees tall, looking down -z
static void projection(float *m, float aspect, float near, float far) {
	float f = 1.0f / tanf(0.5f * 1.2f);
	memset(m, 0, 16 * sizeof(float));
	m[0] = f / aspect;
	m[5] = f;
	m[10] = near / (far - near);
	m[11] = -1.0f;
	m[14] = far * near / (far - near);
}

static unsigned char px[W * H * 4];

static void draw(GLuint prog, float *proj, float ex, int cull, GLuint vao, int count) {
	glBindFramebuffer(GL_FRAMEBUFFER, 1);
	glViewport(0, 0, W, H);
	glClearColor(0.f, 0.f, 0.f, 0.f);
	glClearDepth(0.0);
	glDepthMask(GL_TRUE);
	glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
	glEnable(GL_DEPTH_TEST);
	glDepthFunc(GL_GEQUAL);
	if (cull) glEnable(GL_CULL_FACE); else glDisable(GL_CULL_FACE);
	glUseProgram(prog);
	glUniformMatrix4fv(glGetUniformLocation(prog, "proj"), 1, GL_FALSE, proj);
	glUniform3f(glGetUniformLocation(prog, "eye"), ex, 3.0f, 5.0f);
	glBindVertexArray(vao);
	glDrawArrays(GL_TRIANGLES, 0, count);
	glReadPixels(0, 0, W, H, GL_RGBA, GL_UNSIGNED_BYTE, px);
}

int main(int argc, char **argv) {
	PFNEGLQUERYDEVICESEXTPROC queryDevices = (PFNEGLQUERYDEVICESEXTPROC) eglGetProcAddress("eglQueryDevicesEXT");
	PFNEGLGETPLATFORMDISPLAYEXTPROC platformDisplay = (PFNEGLGETPLATFORMDISPLAYEXTPROC) eglGetProcAddress("eglGetPlatformDisplayEXT");
	PFNEGLQUERYDEVICESTRINGEXTPROC devString = (PFNEGLQUERYDEVICESTRINGEXTPROC) eglGetProcAddress("eglQueryDeviceStringEXT");
	EGLDeviceEXT devs[8];
	EGLint ndev = 0;
	if (!queryDevices || !queryDevices(8, devs, &ndev) || ndev == 0) { fprintf(stderr, "no EGL devices\n"); return 2; }
	EGLDisplay dpy = EGL_NO_DISPLAY;
	for (int i = 0; i < ndev && dpy == EGL_NO_DISPLAY; i++) {
		const char *ext = devString ? devString(devs[i], EGL_EXTENSIONS) : NULL;
		if (ext && strstr(ext, "EGL_MESA_device_software")) dpy = platformDisplay(EGL_PLATFORM_DEVICE_EXT, devs[i], NULL);
	}
	if (dpy == EGL_NO_DISPLAY) { fprintf(stderr, "no Mesa software EGL device\n"); return 2; }
	EGLint maj, min;
	eglInitialize(dpy, &maj, &min);
	eglBindAPI(EGL_OPENGL_API);
	EGLint cfgAttr[] = {EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT, EGL_NONE};
	EGLConfig cfg;
	EGLint ncfg;
	eglChooseConfig(dpy, cfgAttr, &cfg, 1, &ncfg);
	EGLint ctxAttr[] = {EGL_CONTEXT_MAJOR_VERSION, 3, EGL_CONTEXT_MINOR_VERSION, 3, EGL_CONTEXT_OPENGL_PROFILE_MASK,
			EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT, EGL_NONE};
	EGLContext ctx = eglCreateContext(dpy, cfg, EGL_NO_CONTEXT, ctxAttr);
	if (ctx == EGL_NO_CONTEXT || !eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, ctx)) { fprintf(stderr, "no GL context\n"); return 2; }
	printf("# %s / %s\n", (const char *) glGetString(GL_RENDERER), (const char *) glGetString(GL_VERSION));

	GLuint fbo, color, depth;
	glGenFramebuffers(1, &fbo);
	glGenTextures(1, &color);
	glBindTexture(GL_TEXTURE_2D, color);
	glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, W, H, 0, GL_RGBA, GL_UNSIGNED_BYTE, NULL);
	glGenTextures(1, &depth);
	glBindTexture(GL_TEXTURE_2D, depth);
	glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT32F, W, H, 0, GL_DEPTH_COMPONENT, GL_FLOAT, NULL);
	glBindFramebuffer(GL_FRAMEBUFFER, fbo);
	glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
	glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
	if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) { fprintf(stderr, "framebuffer incomplete\n"); return 2; }
	// (the draw function binds framebuffer 1: the first one made)
	if (fbo != 1) { fprintf(stderr, "framebuffer name %u, not 1\n", fbo); return 2; }

	// the plants: N pairs on a grid of 20 by 20 half-block steps, each plane diagonal as the game's (45 degrees), 0.8 to 15.2 sixteenths wide,
	// a block tall; per pair the front quad counter-clockwise from the eye's side and the back quad the other way round, its uv mirrored
	float *v = malloc(N * 2 * 6 * 5 * sizeof(float));
	int n = 0;
	for (int i = 0; i < N; i++) {
		float cx = -5.0f + 0.5f * (i % 20), cz = -1.0f - 0.5f * (i / 20);
		float a = 0.78539816f * ((i & 1) ? 1.0f : -1.0f), c = cosf(a) * 0.45f, s = sinf(a) * 0.45f;
		float x0 = cx - c, z0 = cz - s, x1 = cx + c, z1 = cz + s;
		// front: (x0,0) (x1,0) (x1,1) (x0,1) counter-clockwise seen from +z side of the plane's own frame
		float q[2][4][5] = {
			{{x0, 0, z0, 0, 0}, {x1, 0, z1, 1, 0}, {x1, 1, z1, 1, 1}, {x0, 1, z0, 0, 1}},
			{{x1, 0, z1, 0, 0}, {x0, 0, z0, 1, 0}, {x0, 1, z0, 1, 1}, {x1, 1, z1, 0, 1}},
		};
		for (int k = 0; k < 2; k++) {
			int idx[6] = {0, 1, 2, 2, 3, 0};
			for (int j = 0; j < 6; j++) { memcpy(v + n * 5, q[k][idx[j]], 5 * sizeof(float)); n++; }
		}
	}
	GLuint vao, vbo;
	glGenVertexArrays(1, &vao);
	glBindVertexArray(vao);
	glGenBuffers(1, &vbo);
	glBindBuffer(GL_ARRAY_BUFFER, vbo);
	glBufferData(GL_ARRAY_BUFFER, n * 5 * sizeof(float), v, GL_STATIC_DRAW);
	glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, 5 * sizeof(float), (void *) 0);
	glEnableVertexAttribArray(0);
	glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, 5 * sizeof(float), (void *) (3 * sizeof(float)));
	glEnableVertexAttribArray(1);
	GLuint prog = glCreateProgram();
	glAttachShader(prog, shader(GL_VERTEX_SHADER, VS));
	glAttachShader(prog, shader(GL_FRAGMENT_SHADER, FS));
	glLinkProgram(prog);
	float proj[16];
	projection(proj, (float) W / H, 0.05f, 1000.0f);

	static unsigned char pic[2][W * H * 4], moved[2][W * H * 4];
	for (int cull = 0; cull < 2; cull++) {
		draw(prog, proj, 0.0f, cull, vao, n);
		memcpy(pic[cull], px, sizeof px);
		draw(prog, proj, 1.0f / 64.0f, cull, vao, n);
		memcpy(moved[cull], px, sizeof px);
	}
	for (int cull = 0; cull < 2; cull++) {
		long plants = 0, back = 0, backMoved = 0, swapped = 0;
		for (int i = 0; i < W * H; i++) {
			if (pic[cull][i * 4 + 3] == 0) continue;
			plants++;
			int b = pic[cull][i * 4] > pic[cull][i * 4 + 1], bm = moved[cull][i * 4 + 3] != 0 && moved[cull][i * 4] > moved[cull][i * 4 + 1];
			back += b;
			backMoved += bm;
			swapped += (b != bm);
		}
		printf("culling %-3s: %ld pixels of plant, %ld show the back quad's texture (%.1f%%), %ld from an eye 1/64 block along (%.1f%%); %ld pixels swap sides\n",
				cull ? "on" : "off", plants, back, plants ? 100.0 * back / plants : 0.0, backMoved, plants ? 100.0 * backMoved / plants : 0.0, swapped);
	}
	if (argc > 1) {
		FILE *f = fopen(argv[1], "wb");
		fprintf(f, "P6\n%d %d\n255\n", W * 2, H);
		for (int y = H - 1; y >= 0; y--) {
			for (int cull = 0; cull < 2; cull++) {
				for (int x = 0; x < W; x++) {
					unsigned char *p = pic[cull] + (y * W + x) * 4;
					fputc(p[0], f); fputc(p[1], f); fputc(p[2], f);
				}
			}
		}
		fclose(f);
	}
	return 0;
}
