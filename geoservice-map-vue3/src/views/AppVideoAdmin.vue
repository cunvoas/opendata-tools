<template>
    <div class="text-left align-top">
      <h1 class="text-xl font-semibold mb-3">Saisie des parcs et des entrées</h1>
      <p class="mb-4">
        Les vidéos ci-dessous vous montrent comment saisir les contours des parcs et les entrées de parc.
        <br />
        L'application des parcs est à disposition des associations contributrices.
      </p>

      <div class="my-4 text-center">
        <button
          v-for="(source, index) in sources"
          :key="index"
          @click="changeVideo(index)"
          class="mx-2 px-4 py-2 bg-green-700 text-white border-none rounded cursor-pointer hover:bg-green-800 transition-colors"
          type="button">
          {{ source.videoTitle }}
        </button>
      </div>

      <div class="max-w-[800px] mx-auto my-5">
        <h2 class="text-lg font-medium mb-2">{{ currentVideo.videoTitle }}</h2>

        <video
          id="videoPlayer"
          ref="videoPlayer"
          class="w-full h-auto aspect-video bg-black"
          controls
          preload="metadata"
          :src="videoSource"
          :poster="poster"
        >
          <p>
            Pour voir la vidéo, merci d'activer JavaScript
          </p>
        </video>
      </div>
    </div>
  </template>

  <script>
  const sources = [
    {
        videoTitle: 'Saisir le contour du parc',
        videoSource: 'https://github.com/cunvoas/opendata-tool-spare-data/raw/refs/heads/main/video-aide/SaisirContourParc_1024p.webm',
        poster:      'https://github.com/cunvoas/opendata-tool-spare-data/raw/refs/heads/main/video-aide/SaisirContourParc.png'
     },
    {
        videoTitle: 'Saisir les entrées de parc',
        videoSource: 'https://github.com/cunvoas/opendata-tool-spare-data/raw/refs/heads/main/video-aide/SaisirLesEntrees_1024p.webm',
        poster:      'https://github.com/cunvoas/opendata-tool-spare-data/raw/refs/heads/main/video-aide/SaisirLesEntrees.png'
     }
];

export default {
  name: "AppVideoAdmin",
  data() {
    return {
      currentVideo: sources[0],
      videoSource: sources[0].videoSource,
      poster: sources[0].poster,
      sources
    }
  },
  methods: {
    changeVideo(index) {
      this.currentVideo = sources[index];
      this.videoSource = this.currentVideo.videoSource;
      this.poster = this.currentVideo.poster;

      this.$nextTick(() => {
        const video = this.$refs.videoPlayer;
        if (video) {
          video.load();
        }
      });

      window._paq = window._paq || [];
      window._paq.push(['trackEvent', 'Video Changed', index, this.currentVideo.videoTitle]);
    }
  }
}
  </script>
