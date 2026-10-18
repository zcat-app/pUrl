#include <jni.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <stdint.h>
#include <setjmp.h>
#include <string.h>
#include "jpeglib.h"

/* Original isolated raster job only. No source path, FD, worker, output image or
 * scan receipt leaves this synchronous validator. Every warning is a refusal. */
struct strict_error {
    struct jpeg_error_mgr base;
    jmp_buf jump;
};
struct strict_jpeg {
    struct jpeg_decompress_struct decoder;
    struct strict_error error;
    unsigned char* input;
    int created;
};
static void reject(j_common_ptr decoder) {
    struct strict_error* error=(struct strict_error*)decoder->err;
    longjmp(error->jump,1);
}
static void message(j_common_ptr decoder,int level) {
    if(level<0)reject(decoder); // Includes premature entropy marker/EOF; never stderr.
}
int purl_validate_jpeg(JNIEnv* env,jbyteArray bytes,jint width,jint height) {
    if(!bytes || width<1 || height<1 || width>4096 || height>4096
            || (int64_t)width*height>4000000)return 0;
    jsize length=(*env)->GetArrayLength(env,bytes);
    if(length<1 || length>4*1024*1024)return 0;
    struct strict_jpeg* state=calloc(1,sizeof(*state));
    if(!state)return 0;
    state->input=malloc((size_t)length);
    if(!state->input){free(state);return 0;}
    for(jsize at=0;at<length;at+=32768) {
        jsize count=length-at<32768?length-at:32768;
        (*env)->GetByteArrayRegion(env,bytes,at,count,(jbyte*)(state->input+at));
        if((*env)->ExceptionCheck(env)){free(state->input);free(state);return 0;}
    }
    state->decoder.err=jpeg_std_error(&state->error.base);
    state->error.base.error_exit=reject;
    state->error.base.emit_message=message;
    volatile int accepted=0;
    if(setjmp(state->error.jump)==0) {
        /* Heap-held ownership survives longjmp, including partial creation. */
        state->created=1;
        jpeg_create_decompress(&state->decoder);
        state->decoder.mem->max_memory_to_use=32L*1024*1024;
        jpeg_mem_src(&state->decoder,state->input,(unsigned long)length);
        if(jpeg_read_header(&state->decoder,TRUE)!=JPEG_HEADER_OK
                || state->decoder.data_precision!=8 || state->decoder.arith_code
                || state->decoder.image_width!=(JDIMENSION)width
                || state->decoder.image_height!=(JDIMENSION)height
                || (state->decoder.num_components!=1 && state->decoder.num_components!=3))goto done;
        int samples=0;
        for(int i=0;i<state->decoder.num_components;i++) {
            int horizontal=state->decoder.comp_info[i].h_samp_factor;
            int vertical=state->decoder.comp_info[i].v_samp_factor;
            if(horizontal<1 || horizontal>4 || vertical<1 || vertical>4)goto done;
            samples+=horizontal*vertical;
        }
        if(samples>10)goto done;
        state->decoder.out_color_space=JCS_RGB;
        state->decoder.quantize_colors=FALSE;
        if(!jpeg_start_decompress(&state->decoder)
                || state->decoder.output_width!=(JDIMENSION)width
                || state->decoder.output_height!=(JDIMENSION)height
                || state->decoder.output_components!=3)goto done;
        JSAMPARRAY row=(*state->decoder.mem->alloc_sarray)((j_common_ptr)&state->decoder,
                JPOOL_IMAGE,(JDIMENSION)width*3,1);
        while(state->decoder.output_scanline<state->decoder.output_height)
            if(jpeg_read_scanlines(&state->decoder,row,1)!=1)goto done;
        if(!jpeg_finish_decompress(&state->decoder))goto done;
        accepted=1;
    }
done:
    if(state->created)jpeg_destroy_decompress(&state->decoder);
    volatile unsigned char* clear=state->input;
    for(jsize i=0;i<length;i++)clear[i]=0;
    free(state->input);free(state);
    return accepted;
}
