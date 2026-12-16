// glcompile VERT FRAG [VERT FRAG ...]: compiles and links each pair of GLSL files with the OpenGL driver, offscreen (EGL, no
// window), one at a time, and prints for each its time and the process's resident memory: before, the peak while the driver
// compiled it, after, once the program is deleted, and after malloc_trim. A measure of what the driver's compiler costs a shader, outside the game. Run it with the driver's
// disk cache off (__GL_SHADER_DISK_CACHE=0) for a cold compile, as on a player's first start; through the GPU gate.
//
//   cc -O2 -o glcompile glcompile.c -lEGL -lOpenGL -lpthread
#define GL_GLEXT_PROTOTYPES 1
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GL/glcorearb.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include <malloc.h>

static volatile long peak_kb;
static volatile int sampling = 1;

static long rss_kb(void) {
	FILE *f = fopen("/proc/self/statm", "r");
	long size = 0, res = 0;
	if (f) {
		if (fscanf(f, "%ld %ld", &size, &res) != 2) res = 0;
		fclose(f);
	}
	return res * (sysconf(_SC_PAGESIZE) / 1024);
}

static void *sampler(void *arg) {
	(void) arg;
	while (sampling) {
		long r = rss_kb();
		if (r > peak_kb) peak_kb = r;
		usleep(2000);
	}
	return NULL;
}

static char *slurp(const char *path) {
	FILE *f = fopen(path, "rb");
	if (!f) { perror(path); exit(2); }
	fseek(f, 0, SEEK_END);
	long n = ftell(f);
	fseek(f, 0, SEEK_SET);
	char *b = malloc(n + 1);
	if (fread(b, 1, n, f) != (size_t) n) { perror(path); exit(2); }
	b[n] = 0;
	fclose(f);
	return b;
}

static double now(void) {
	struct timespec t;
	clock_gettime(CLOCK_MONOTONIC, &t);
	return t.tv_sec + t.tv_nsec / 1e9;
}

static GLuint shader(GLenum type, const char *path) {
	char *src = slurp(path);
	GLuint s = glCreateShader(type);
	const char *p = src;
	glShaderSource(s, 1, &p, NULL);
	glCompileShader(s);
	free(src);
	return s;
}

int main(int argc, char **argv) {
	if (argc < 3 || (argc - 1) % 2) {
		fprintf(stderr, "glcompile VERT FRAG [VERT FRAG ...]\n");
		return 2;
	}
	PFNEGLQUERYDEVICESEXTPROC queryDevices = (PFNEGLQUERYDEVICESEXTPROC) eglGetProcAddress("eglQueryDevicesEXT");
	PFNEGLGETPLATFORMDISPLAYEXTPROC platformDisplay = (PFNEGLGETPLATFORMDISPLAYEXTPROC) eglGetProcAddress("eglGetPlatformDisplayEXT");
	PFNEGLQUERYDEVICESTRINGEXTPROC devString = (PFNEGLQUERYDEVICESTRINGEXTPROC) eglGetProcAddress("eglQueryDeviceStringEXT");
	EGLDeviceEXT devs[8];
	EGLint ndev = 0;
	if (!queryDevices || !queryDevices(8, devs, &ndev) || ndev == 0) { fprintf(stderr, "no EGL devices\n"); return 1; }
	EGLDisplay dpy = EGL_NO_DISPLAY;
	for (int i = 0; i < ndev && dpy == EGL_NO_DISPLAY; i++) {
		const char *ext = devString ? devString(devs[i], EGL_EXTENSIONS) : NULL;
		// (the NVIDIA card: its device has EGL_NV_device_cuda; mesa's software device has none)
		if (ext && strstr(ext, "EGL_NV_device_cuda")) {
			dpy = platformDisplay(EGL_PLATFORM_DEVICE_EXT, devs[i], NULL);
		}
	}
	if (dpy == EGL_NO_DISPLAY) { fprintf(stderr, "no NVIDIA EGL device\n"); return 1; }
	EGLint maj, min;
	if (!eglInitialize(dpy, &maj, &min)) { fprintf(stderr, "eglInitialize failed\n"); return 1; }
	eglBindAPI(EGL_OPENGL_API);
	EGLint cfgAttr[] = {EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT, EGL_NONE};
	EGLConfig cfg;
	EGLint ncfg;
	if (!eglChooseConfig(dpy, cfgAttr, &cfg, 1, &ncfg) || ncfg == 0) { fprintf(stderr, "no EGL config\n"); return 1; }
	EGLint ctxAttr[] = {EGL_CONTEXT_MAJOR_VERSION, 3, EGL_CONTEXT_MINOR_VERSION, 3, EGL_CONTEXT_OPENGL_PROFILE_MASK,
			EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT, EGL_NONE};
	EGLContext ctx = eglCreateContext(dpy, cfg, EGL_NO_CONTEXT, ctxAttr);
	if (ctx == EGL_NO_CONTEXT || !eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, ctx)) { fprintf(stderr, "no GL context\n"); return 1; }
	printf("# %s / %s\n", (const char *) glGetString(GL_RENDERER), (const char *) glGetString(GL_VERSION));
	printf("# file\tseconds\tbefore_MB\tpeak_MB\tafter_MB\tpeak_over_before_MB\tok\tdeleted_MB\ttrimmed_MB\n");
	fflush(stdout);
	pthread_t th;
	pthread_create(&th, NULL, sampler, NULL);
	for (int i = 1; i + 1 < argc; i += 2) {
		long before = rss_kb();
		peak_kb = before;
		double t0 = now();
		GLuint prog = glCreateProgram();
		GLuint vs = shader(GL_VERTEX_SHADER, argv[i]);
		GLuint fs = shader(GL_FRAGMENT_SHADER, argv[i + 1]);
		glAttachShader(prog, vs);
		glAttachShader(prog, fs);
		glLinkProgram(prog);
		GLint ok = 0;
		glGetProgramiv(prog, GL_LINK_STATUS, &ok);
		double secs = now() - t0;
		usleep(20000);
		long peak = peak_kb, after = rss_kb();
		if (!ok) {
			char log[4096];
			glGetProgramInfoLog(prog, sizeof log, NULL, log);
			fprintf(stderr, "%s: link failed: %s\n", argv[i + 1], log);
			glGetShaderInfoLog(fs, sizeof log, NULL, log);
			fprintf(stderr, "%s\n", log);
		}
		glDeleteShader(vs);
		glDeleteShader(fs);
		glDeleteProgram(prog);
		glFinish();
		usleep(500000);
		long deleted = rss_kb();
		malloc_trim(0);
		usleep(100000);
		long trimmed = rss_kb();
		printf("%s\t%.1f\t%ld\t%ld\t%ld\t%ld\t%s\t%ld\t%ld\n", argv[i + 1], secs, before / 1024, peak / 1024, after / 1024, (peak - before) / 1024, ok ? "ok" : "FAIL", deleted / 1024, trimmed / 1024);
		fflush(stdout);
	}
	sampling = 0;
	pthread_join(th, NULL);
	eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
	eglDestroyContext(dpy, ctx);
	eglTerminate(dpy);
	return 0;
}
