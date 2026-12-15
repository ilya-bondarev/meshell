// SPDX-License-Identifier: GPL-3.0-or-later
// Standalone tinyasr filter: model, VAD and language arguments; 16 kHz mono s16le in, NDJSON out.
#define _POSIX_C_SOURCE 200809L
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <stdlib.h>
#include <unistd.h>
#include "tinyasr.h"

struct mapping { const uint8_t *bytes; size_t len; };
static struct mapping map(const char *path) {
    struct mapping m={0}; struct stat st;
    int fd=open(path,O_RDONLY|O_CLOEXEC|O_NOFOLLOW);
    if(fd<0) return m;
    if(!fstat(fd,&st) && S_ISREG(st.st_mode) && st.st_size>0 && st.st_size<=64*1024*1024) {
        void *data=mmap(NULL,st.st_size,PROT_READ,MAP_PRIVATE,fd,0);
        if(data!=MAP_FAILED) m=(struct mapping){data,(size_t)st.st_size};
    }
    close(fd); return m;
}
int main(int argc,char **argv) {
    if(argc!=4 || tinyasr_version()!=9) return 1;
    // One full-context decode, not speculative re-decodes on every pause. Nothing touches disk.
    size_t limit=16000*120, used=0, n;
    float *pcm=malloc(limit*sizeof(*pcm));
    if(!pcm) return 3;
    int16_t samples[2560];
    while((n=fread(samples,sizeof(*samples),sizeof(samples)/sizeof(*samples),stdin))!=0) {
        if(used+n>limit) return 3;
        for(size_t j=0;j<n;++j) pcm[used++]=samples[j]/32768.f;
    }
    if(ferror(stdin) || !used) return 3;
    // Load weights only after capture, never while waiting for speech or blocking the mic pipe.
    struct mapping model=map(argv[1]),vad=map(argv[2]);
    if(!model.bytes || !vad.bytes) return 2;
    tinyasr_models *m=tinyasr_load(model.bytes,model.len,vad.bytes,vad.len,NULL,0);
    munmap((void *)model.bytes,model.len); munmap((void *)vad.bytes,vad.len);
    if(!m) return 2;
    // Do not let an unsupported language silently enable all decoders.
    uint32_t i=0;
    while(i<tinyasr_lang_count(m) && strcmp(tinyasr_lang(m,i),argv[3])) ++i;
    if(i==tinyasr_lang_count(m)) return 2;
    tinyasr_file *file=tinyasr_file_new(m,pcm,used,argv[3],0);
    free(pcm);
    if(!file) return 3;
    const char *words;
    while((words=tinyasr_file_next(file))!=NULL) {
        if(puts(words)<0 || fflush(stdout)) return 3;
    }
    tinyasr_file_free(file); tinyasr_free(m);
    return 0;
}
