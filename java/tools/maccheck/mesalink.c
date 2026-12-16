// mesalink DIR NAME...: compiles and links DIR/NAME.vert + DIR/NAME.frag (the driver's GLSL, from MacGlTranslate or a game run's
// -Dorbital.warmup.dump) on Mesa's software renderer (llvmpipe; no graphics card), offscreen (EGL, no window), with a 3.3 core
// context asked for as the game asks. tools/maccheck/run.sh sets Mesa up as a Mac's OpenGL 4.1 (MESA_GL_VERSION_OVERRIDE,
// MESA_GLSL_VERSION_OVERRIDE, MESA_EXTENSION_OVERRIDE). Prints a line per pipeline (OK or FAIL and the driver's words) and the
// renderer, version and extension count first. Exit 1 if any fails.
//
//   cc -O2 -o mesalink mesalink.c -lEGL -lOpenGL
#define GL_GLEXT_PROTOTYPES 1
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GL/glcorearb.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static char *slurp(const char *path) {
	FILE *f = fopen(path, "rb");
	if (!f) return NULL;
	fseek(f, 0, SEEK_END);
	long n = ftell(f);
	fseek(f, 0, SEEK_SET);
	char *b = malloc(n + 1);
	if (fread(b, 1, n, f) != (size_t) n) { fclose(f); free(b); return NULL; }
	b[n] = 0;
	fclose(f);
	return b;
}

static GLuint shader(GLenum type, const char *src) {
	GLuint s = glCreateShader(type);
	glShaderSource(s, 1, &src, NULL);
	glCompileShader(s);
	return s;
}

static void squash(char *s) { for (; *s; s++) if (*s == '\n') *s = ' '; }

int main(int argc, char **argv) {
	if (argc < 3) { fprintf(stderr, "mesalink DIR NAME...\n"); return 2; }
	PFNEGLQUERYDEVICESEXTPROC queryDevices = (PFNEGLQUERYDEVICESEXTPROC) eglGetProcAddress("eglQueryDevicesEXT");
	PFNEGLGETPLATFORMDISPLAYEXTPROC platformDisplay = (PFNEGLGETPLATFORMDISPLAYEXTPROC) eglGetProcAddress("eglGetPlatformDisplayEXT");
	PFNEGLQUERYDEVICESTRINGEXTPROC devString = (PFNEGLQUERYDEVICESTRINGEXTPROC) eglGetProcAddress("eglQueryDeviceStringEXT");
	EGLDeviceEXT devs[8];
	EGLint ndev = 0;
	if (!queryDevices || !queryDevices(8, devs, &ndev) || ndev == 0) { fprintf(stderr, "no EGL devices\n"); return 2; }
	EGLDisplay dpy = EGL_NO_DISPLAY;
	for (int i = 0; i < ndev && dpy == EGL_NO_DISPLAY; i++) {
		const char *ext = devString ? devString(devs[i], EGL_EXTENSIONS) : NULL;
		// (Mesa's software device only, never the card)
		if (ext && strstr(ext, "EGL_MESA_device_software")) dpy = platformDisplay(EGL_PLATFORM_DEVICE_EXT, devs[i], NULL);
	}
	if (dpy == EGL_NO_DISPLAY) { fprintf(stderr, "no Mesa software EGL device\n"); return 2; }
	EGLint maj, min;
	if (!eglInitialize(dpy, &maj, &min)) { fprintf(stderr, "eglInitialize failed\n"); return 2; }
	eglBindAPI(EGL_OPENGL_API);
	EGLint cfgAttr[] = {EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT, EGL_NONE};
	EGLConfig cfg;
	EGLint ncfg;
	if (!eglChooseConfig(dpy, cfgAttr, &cfg, 1, &ncfg) || ncfg == 0) { fprintf(stderr, "no EGL config\n"); return 2; }
	EGLint ctxAttr[] = {EGL_CONTEXT_MAJOR_VERSION, 3, EGL_CONTEXT_MINOR_VERSION, 3, EGL_CONTEXT_OPENGL_PROFILE_MASK,
			EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT, EGL_CONTEXT_OPENGL_FORWARD_COMPATIBLE, EGL_TRUE, EGL_NONE};
	EGLContext ctx = eglCreateContext(dpy, cfg, EGL_NO_CONTEXT, ctxAttr);
	if (ctx == EGL_NO_CONTEXT || !eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, ctx)) { fprintf(stderr, "no GL context\n"); return 2; }
	GLint next = 0, nbin = 0;
	glGetIntegerv(GL_NUM_EXTENSIONS, &next);
	glGetIntegerv(GL_NUM_PROGRAM_BINARY_FORMATS, &nbin);
	printf("# %s / %s / GLSL %s / %d extensions / %d program binary formats\n", (const char *) glGetString(GL_RENDERER),
			(const char *) glGetString(GL_VERSION), (const char *) glGetString(GL_SHADING_LANGUAGE_VERSION), next, nbin);
	fflush(stdout);
	int bad = 0;
	char path[4096];
	static char log[65536];
	for (int i = 2; i < argc; i++) {
		snprintf(path, sizeof path, "%s/%s.vert", argv[1], argv[i]);
		char *vsrc = slurp(path);
		snprintf(path, sizeof path, "%s/%s.frag", argv[1], argv[i]);
		char *fsrc = slurp(path);
		if (!vsrc || !fsrc) { printf("MISSING %s\n", argv[i]); bad++; continue; }
		GLuint prog = glCreateProgram();
		GLuint vs = shader(GL_VERTEX_SHADER, vsrc), fs = shader(GL_FRAGMENT_SHADER, fsrc);
		glAttachShader(prog, vs);
		glAttachShader(prog, fs);
		glLinkProgram(prog);
		GLint vok = 0, fok = 0, ok = 0;
		glGetShaderiv(vs, GL_COMPILE_STATUS, &vok);
		glGetShaderiv(fs, GL_COMPILE_STATUS, &fok);
		glGetProgramiv(prog, GL_LINK_STATUS, &ok);
		if (vok && fok && ok) {
			printf("OK      %s\n", argv[i]);
		} else {
			bad++;
			log[0] = 0;
			if (!vok) glGetShaderInfoLog(vs, sizeof log, NULL, log);
			else if (!fok) glGetShaderInfoLog(fs, sizeof log, NULL, log);
			else glGetProgramInfoLog(prog, sizeof log, NULL, log);
			log[600] = 0;
			squash(log);
			printf("FAIL    %s  (%s) %s\n", argv[i], !vok ? "vertex" : !fok ? "fragment" : "link", log);
		}
		fflush(stdout);
		glDeleteShader(vs);
		glDeleteShader(fs);
		glDeleteProgram(prog);
		free(vsrc);
		free(fsrc);
	}
	eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
	eglDestroyContext(dpy, ctx);
	eglTerminate(dpy);
	return bad ? 1 : 0;
}
