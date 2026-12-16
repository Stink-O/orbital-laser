// intfetch: what texelFetch reads from an integer texture (R32UI, RG32UI) and from R32F/RGBA32F/RGBA16F ones, bound with each
// sampler the port could use: the game's FilterMode.NEAREST sampler (GL_NEAREST_MIPMAP_LINEAR, as GlSampler sets it) and a plain
// GL_NEAREST one. The GL spec makes an integer texture incomplete under any min filter but NEAREST and NEAREST_MIPMAP_NEAREST
// (an incomplete texture reads 0); a strict driver (Mesa, Apple's) follows it, NVIDIA's reads the texel anyway. Offscreen (EGL):
// Mesa's software device by default, `intfetch nvidia` for the card's (through the GPU gate).
//
//   cc -O2 -o intfetch intfetch.c -lEGL -lOpenGL
#define GL_GLEXT_PROTOTYPES 1
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GL/glcorearb.h>
#include <stdio.h>
#include <string.h>

static const char *VS = "#version 330\nvoid main(){vec2 p=vec2((gl_VertexID<<1)&2,gl_VertexID&2);gl_Position=vec4(p*2.0-1.0,0.0,1.0);}\n";
static const char *FS_U = "#version 330\nuniform usampler2D t;out uvec4 o;void main(){o=texelFetch(t,ivec2(0,0),0);}\n";
static const char *FS_F = "#version 330\nuniform sampler2D t;out vec4 o;void main(){o=texelFetch(t,ivec2(0,0),0);}\n";

static GLuint program(const char *fs) {
	GLuint p = glCreateProgram(), v = glCreateShader(GL_VERTEX_SHADER), f = glCreateShader(GL_FRAGMENT_SHADER);
	glShaderSource(v, 1, &VS, NULL); glCompileShader(v);
	glShaderSource(f, 1, &fs, NULL); glCompileShader(f);
	glAttachShader(p, v); glAttachShader(p, f); glLinkProgram(p);
	return p;
}

int main(int argc, char **argv) {
	int nv = argc > 1 && !strcmp(argv[1], "nvidia");
	PFNEGLQUERYDEVICESEXTPROC qd = (PFNEGLQUERYDEVICESEXTPROC) eglGetProcAddress("eglQueryDevicesEXT");
	PFNEGLGETPLATFORMDISPLAYEXTPROC pd = (PFNEGLGETPLATFORMDISPLAYEXTPROC) eglGetProcAddress("eglGetPlatformDisplayEXT");
	PFNEGLQUERYDEVICESTRINGEXTPROC ds = (PFNEGLQUERYDEVICESTRINGEXTPROC) eglGetProcAddress("eglQueryDeviceStringEXT");
	EGLDeviceEXT devs[8]; EGLint n = 0; qd(8, devs, &n);
	EGLDisplay d = EGL_NO_DISPLAY;
	for (int i = 0; i < n && d == EGL_NO_DISPLAY; i++) {
		const char *e = ds(devs[i], EGL_EXTENSIONS);
		if (e && strstr(e, nv ? "EGL_NV_device_cuda" : "EGL_MESA_device_software")) d = pd(EGL_PLATFORM_DEVICE_EXT, devs[i], NULL);
	}
	if (d == EGL_NO_DISPLAY) { fprintf(stderr, "no device\n"); return 2; }
	eglInitialize(d, NULL, NULL); eglBindAPI(EGL_OPENGL_API);
	EGLint ca[] = {EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT, EGL_NONE}; EGLConfig c; EGLint nc;
	eglChooseConfig(d, ca, &c, 1, &nc);
	EGLint xa[] = {EGL_CONTEXT_MAJOR_VERSION, 3, EGL_CONTEXT_MINOR_VERSION, 3, EGL_CONTEXT_OPENGL_PROFILE_MASK, EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT, EGL_NONE};
	EGLContext x = eglCreateContext(d, c, EGL_NO_CONTEXT, xa);
	eglMakeCurrent(d, EGL_NO_SURFACE, EGL_NO_SURFACE, x);
	printf("# %s / %s\n", glGetString(GL_RENDERER), glGetString(GL_VERSION));
	GLuint vao; glGenVertexArrays(1, &vao); glBindVertexArray(vao);
	struct { const char *name; GLenum ifmt, fmt, type; int integer; } F[] = {
		{"R32UI", GL_R32UI, GL_RED_INTEGER, GL_UNSIGNED_INT, 1}, {"RG32UI", GL_RG32UI, GL_RG_INTEGER, GL_UNSIGNED_INT, 1},
		{"R32F", GL_R32F, GL_RED, GL_FLOAT, 0}, {"RGBA32F", GL_RGBA32F, GL_RGBA, GL_FLOAT, 0}, {"RGBA16F", GL_RGBA16F, GL_RGBA, GL_FLOAT, 0}};
	GLenum filters[] = {GL_NEAREST_MIPMAP_LINEAR, GL_NEAREST};
	const char *fname[] = {"game NEAREST (NEAREST_MIPMAP_LINEAR)", "plain GL_NEAREST"};
	for (unsigned k = 0; k < sizeof F / sizeof F[0]; k++) {
		GLuint t; glGenTextures(1, &t); glBindTexture(GL_TEXTURE_2D, t);
		glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
		glTexStorage2D(GL_TEXTURE_2D, 1, F[k].ifmt, 4, 4);
		unsigned ud[64]; float fd[64];
		for (int i = 0; i < 64; i++) { ud[i] = 1234567u; fd[i] = 0.75f; }
		glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 4, 4, F[k].fmt, F[k].type, F[k].integer ? (void *) ud : (void *) fd);
		GLuint rt, fb; glGenTextures(1, &rt); glBindTexture(GL_TEXTURE_2D, rt);
		glTexStorage2D(GL_TEXTURE_2D, 1, F[k].integer ? GL_RGBA32UI : GL_RGBA32F, 1, 1);
		glGenFramebuffers(1, &fb); glBindFramebuffer(GL_FRAMEBUFFER, fb);
		glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, rt, 0);
		glViewport(0, 0, 1, 1);
		GLuint p = program(F[k].integer ? FS_U : FS_F); glUseProgram(p);
		glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, t); glUniform1i(glGetUniformLocation(p, "t"), 0);
		for (int s = 0; s < 2; s++) {
			GLuint sm; glGenSamplers(1, &sm);
			glSamplerParameteri(sm, GL_TEXTURE_MIN_FILTER, filters[s]); glSamplerParameteri(sm, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
			glBindSampler(0, sm);
			glDrawArrays(GL_TRIANGLES, 0, 3);
			if (F[k].integer) { unsigned o[4] = {0}; glReadPixels(0, 0, 1, 1, GL_RGBA_INTEGER, GL_UNSIGNED_INT, o);
				printf("%-8s %-38s reads %u%s\n", F[k].name, fname[s], o[0], o[0] == 1234567u ? "" : "   <- WRONG (the texture is incomplete)"); }
			else { float o[4] = {0}; glReadPixels(0, 0, 1, 1, GL_RGBA, GL_FLOAT, o);
				printf("%-8s %-38s reads %.2f%s\n", F[k].name, fname[s], o[0], o[0] == 0.75f ? "" : "   <- WRONG"); }
			glBindSampler(0, 0); glDeleteSamplers(1, &sm);
		}
	}
	printf("# GL error: 0x%x\n", glGetError());
	return 0;
}
