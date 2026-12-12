<script>
import {
  LMap,
  LTileLayer,
  LControl,
  LControlLayers,
  LGeoJson,
  LMarker,
  LIcon,
  LPolygon,
  LControlScale,
} from "@vue-leaflet/vue-leaflet";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import "leaflet-fullscreen/dist/leaflet.fullscreen.css";
import "leaflet-fullscreen/dist/Leaflet.fullscreen.js";
import { ref } from 'vue';
import { hexToRgba } from "../utils/color.js";
import { getNdviCategory, getNdviColor, NDVI_CONTOUR_DALTONIEN } from "../utils/ndvi.js";
import { interpreterStatistiquesNdvi } from "../utils/ndviInterpretation.js";
import { availableIndices, vegetationEvaluation, anomalieLabel } from "../utils/vegetation.js";
import { features, DATA_MODE, STATIC_ON_GIT, DYNAMIC_ON_LOCAL } from "../utils/config.js";
import axios from 'axios';
import { buildShareableUrl, isActive } from '../utils/urlParams.js';
import debounce from 'lodash/debounce';

// Les infobulles Leaflet sont injectées en HTML : les libellés issus des données (noms, commentaires) doivent être échappés.
function escapeHtml(value) {
  return String(value ?? '').replace(/[&<>"']/g, (char) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  })[char]);
}

// Texte échappé dont les <br> saisis et les sauts de ligne deviennent des retours à la ligne.
function escapeHtmlWithLineBreaks(value) {
  return escapeHtml(value).replace(/&lt;br\s*\/?&gt;|\r?\n/gi, '<br>');
}

// needs to be here for map coloring
// Fonction pour obtenir les couleurs des parcs selon le mode (normal ou daltonien)
function getParkColor(oms, actif, colorblindMode = false) {
  let fillColor = '#3aa637'; // Couleur par défaut (parc inclus OMS) - vert
  
  if (colorblindMode) {
    // Palette adaptée aux daltoniens
    if (actif === false) {
      fillColor = '#9467BD';  // Violet pour parcs inactifs
    } else if (oms === false) {
      fillColor = '#FF7F0E';  // Orange pour parcs exclus OMS
    } else if (oms === true) {
      fillColor = '#2CA02C';  // Vert foncé pour parcs inclus OMS
    }
  } else {
    // Palette classique
    if (actif === false) {
      fillColor = '#DC20E9';  // Magenta pour parcs inactifs
    } else if (oms === false) {
      fillColor = '#e96020';  // Orange pour parcs exclus OMS
    } else if (oms === true) {
      fillColor = '#3aa637';  // Vert pour parcs inclus OMS
    }
  }
  return fillColor;
}

// Helpers palettes/paramètres pour réduire la complexité
function selectSquarePalette(colorblindMode = false) {
  if (colorblindMode) {
    return {
      level1: '#d73027', // très faible
      level2: '#fc8d59', // faible
      level3: '#fee090', // moyen
      level4: '#4575b4', // bon
      level5: '#91bfdb', // très bon
    };
  }
  return {
    level1: '#0000e8',
    level2: '#6060e8',
    level3: '#b0b0e8',
    level4: '#578817',
    level5: '#57ee17',
  };
}

function densityParams(zoneDense) {
  // valeurs par défaut (dense)
  const paramsDense = { densiteMin: 10, densiteMax: 12, p25: 3, p50: 6 };
  const paramsNoDense = { densiteMin: 25, densiteMax: 45, p25: 8, p50: 17 };
  return zoneDense === false ? paramsNoDense : paramsDense;
}

// Fonction pour obtenir les couleurs selon le mode (normal ou daltonien)
function getSquareColor(zoneDense, densite, colorblindMode = false) {
  // Gris neutre pour valeurs non calculées
  const color = '#959595';

  if (densite === null || densite === 'N/A' || densite === '') {
    return color;
  }

  const value = Number.parseFloat(String(densite).replace(",", "."));
  const { level1, level2, level3, level4, level5 } = selectSquarePalette(colorblindMode);
  const { densiteMin, densiteMax, p25, p50 } = densityParams(zoneDense);

  if (zoneDense === false || zoneDense === true) {
    if (value >= densiteMax) return level5; // Excellent
    if (value >= densiteMin) return level4; // Bon
    if (value < p25) return level1;         // Très faible
    if (value < p50) return level2;         // Faible
    return level3;                          // Moyen
  }

  return color;
}

/**
 * Construit le HTML de la légende des couleurs (densité ou périurbain).
 * @param {boolean} legendeDense - true pour la légende dense, false pour la périurbaine.
 * @param {boolean} [colorblindMode=false] - utilise la palette adaptée au daltonisme.
 * @returns {string} HTML de la légende.
 */
function getColorLegend(legendeDense, colorblindMode = false) {
  
  const gradesDense = ['0','3','7','10','12'];
  const gradesSubur = ['0','8','17','25','45'];
		const labels = [];
		let from, to;
    let grades = [];

    if (legendeDense) {
      labels.push('&nbsp; accessibles à 300 m maxi');
      labels.push('&nbsp;<b>Zone dense</b>');
      grades =  gradesDense;
    } else {
      labels.push('&nbsp; accessibles à 1200 m maxi');
      labels.push('&nbsp;<b>Zone périurbaine</b>');
      grades = gradesSubur;
    }
    labels.push(`<i style="border:1px solid #4b5563;background:${hexToRgba(getSquareColor(true, null, colorblindMode), 0.4)}"></i> non calculé`);



 		for (let i = 0; i < grades.length; i++) {
			from = grades[i];
			to = grades[i + 1];

      const tSurface = `${from}${to ? `&ndash;${to}` : '+'}`;
      const tColors = `<i style="border:1px solid #4b5563;background:${hexToRgba(getSquareColor(legendeDense, from, colorblindMode), 0.4)}"></i> `;
			
      labels.push(tColors+tSurface);

      //labels.push(dense+subur+tSurface);
      /*
      if (legendeDense) {
        labels.push(dense+tSurface);
      } else {
        labels.push(subur+tSurface);
      }
        */
		}
    

  
    return labels.join('<br>');
  }


// Sélection des calques mémorisée à l'activation du mode NDVI, restaurée à sa sortie.
const CALQUES_AVANT_NDVI = 'layers-avant-ndvi';

export default {
  name: "Isochrone",
  props: {
    msg: String,
    location: Object
  },
  components: {
    LMap,
    LGeoJson,
    LPolygon,
    LIcon,
    LMarker,
    LTileLayer,
    LControl,
    LControlScale,
    LControlLayers,
  },
  
  setup() {
    const leafletMap = ref(null);
    return { leafletMap } // expose map ref
  },
  created () {
     // La légende est créée avec le mode colorblind déjà chargé depuis data()
     this.htmlLegend = getColorLegend(true, this.colorblindMode);
     console.log('Isochrone created - colorblindMode:', this.colorblindMode);
  },
  data() {
    // Récupérer le mode daltonien depuis le localStorage dès l'initialisation
    const savedColorblindMode = localStorage.getItem('colorblindMode');
    const colorblindMode = savedColorblindMode !== null ? savedColorblindMode === 'true' : false;
    
    return {
      htmlLegend: null,
      leafletMap: null,
      loading: false,
      showIsochrones: false,
      showCarre: true,
      showParcs: false,
      showCadastre: false,
      colorblindMode,
      ndviMode: false,
      ndviEnabled: features.ndvi,
      refreshKey: 0,
      legendeDense: true,
      zoom: 14,
      minZoom: 10,
      maxZoom: 18,
      center: [50.6349747, 3.046428], // Default center
      bounds: null,
      boundSwLat: 0,
      boundSwLng: 0,
      boundNeLat: 0,
      boundNeLng: 0,
      geojsonCadastre: null,
      geojsonCarre: null,
      geojsonIsochrone: null,
      geojsonParcs: null,
      annee: "2021",
      region: "9",
      com2co: "1",
      shareableUrl: null,
      fillColor: "#A0DCA0",
      tileProviders: [
        {
          name: "Carte OpenStreetMap",
          visible: true,
          attribution:
            '&copy; <a target="_blank" href="http://osm.org/copyright">OpenStreetMap</a>',
          url: "https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png",
          maxZoom: 19,
          minZoom: 10,
        },
        {
          name: "Carte WorldStreetMap",
          visible: false,
          url: "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}",
          attribution: "ArcGIS World Street Map (Esri)",
          maxZoom: 19,
          minZoom: 10,
        },
        {
          name: "Satellite ArcGisOnline",
          visible: false,
          url: "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
          attribution:
            '&copy; <a href="https://www.arcgis.com/">ArcGisOnline</a>',
          maxZoom: 19,
          minZoom: 10,
        },
        {
          name: "Vues Aérienne IGN",
          visible: false,
          url: "https://data.geopf.fr/wmts?REQUEST=GetTile&SERVICE=WMTS&VERSION=1.0.0&STYLE=normal&TILEMATRIXSET=PM&FORMAT=image/jpeg&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&LAYER=ORTHOIMAGERY.ORTHOPHOTOS",
          attribution: '&copy; <a href="https://geoservices.ign.fr/services-geoplateforme-diffusion">IGN GeoPortail</a> ',
          tileSize: 256,
          maxZoom: 18,
          minZoom: 10,
        },
        // Global Building Atlas TMS server is currently unavailable
        // The server at tubvsig-so2sat-vm1.srv.mwn.de experiences periodic downtime due to high traffic
        // See: https://github.com/zhu-xlab/GlobalBuildingAtlas/blob/main/README.md#faq
        // TODO: Re-enable when server is stable or use alternative tile service
        /*
        {
          name: "Global Building Atlas",
          visible: false,
          url: "https://tubvsig-so2sat-vm1.srv.mwn.de/geoserver/gwc/service/tms/1.0.0/global3D:volume_480m@EPSG:900913@png/{z}/{x}/{y}.png",
       wfsUrl: "https://tubvsig-so2sat-vm1.srv.mwn.de/geoserver/ows?service=WFS&version=2.0.0&request=GetFeature&typeNames=global3D:lod1_global&outputFormat=application/json&srsName=EPSG:4326&bbox=3.1097331237792973,50.62802013834752,3.1137331237792973,50.628558068476174,EPSG:4326",
          attribution: '&copy; <a href="https://github.com/zhu-xlab/GlobalBuildingAtlas" target="_blank">GlobalBuildingAtlas</a> (Volume Preview)',
          tms: true,
          tileSize: 256,
          maxZoom: 19,
          minZoom: 17,
        },
        */
      ],
      addressIcon: L.icon({
        iconUrl: '../assets/location.png', // Replace with the path to your address icon
        iconSize: [25, 41], // Size of the icon
        iconAnchor: [12, 41], // Point of the icon which will correspond to marker's location
        popupAnchor: [1, -34], // Point from which the popup should open relative to the iconAnchor
      })
    };
  },
  watch: {
    location: { 
      /**
       * Vue watcher handler for location changes.
       * Triggered when the observed location property changes.
       * @param {Object} newLocation - The updated location object.
       */
      handler(newLocation) {
        if (!newLocation) return;
        this.updateCenterAndZoom(newLocation);
        this.updateRegionIfChanged(newLocation);
        this.updateCom2coIfChanged(newLocation);
      },
      immediate: true,
      deep: true
    },
    showParcs(newValue) {
      this.$emit('parcs-visibility-changed', newValue);
    }
  },
  methods: {
    updateCenterAndZoom(newLocation) {
      if (!(newLocation.lonX && newLocation.latY)) return;
      this.center = [newLocation.latY, newLocation.lonX];
      if (newLocation.locType === 'city') {
        this.zoom = 14;
      } else if (newLocation.locType === 'address') {
        this.zoom = 17;
      }

        
      // 📊 Envoyer l'événement à Matomo
      const cityName = newLocation.cityName || 'Unknown';
      const locType = newLocation.locType || 'city';
      window._paq = window._paq || [];
      window._paq.push(['trackEvent', 'City Map', locType, cityName]);


      this.debouncedFetchCommune(newLocation.latY, newLocation.lonX);
    },
    updateRegionIfChanged(newLocation) {
      if (newLocation.regionId && this.region !== newLocation.regionId) {
        this.region = newLocation.regionId;
      }
    },
    updateCom2coIfChanged(newLocation) {
      if (!(newLocation.com2coId && this.com2co !== newLocation.com2coId)) return;
      this.com2co = newLocation.com2coId;
      this.callGeoJsonParcs();
      this.callGeoJsonIsochrones();
      this.callGeoJsonCarres();
      this.callGeoJsonCadastre();
      this.updateShareableUrl();
    },
    isFullscreen() {
      return (
        document.fullscreenElement ||
        document.webkitFullscreenElement ||
        document.mozFullScreenElement ||
        document.msFullscreenElement
      );
    },
    requestFullscreen(element) {
      const fn =
        element.requestFullscreen ||
        element.webkitRequestFullscreen ||
        element.mozRequestFullScreen ||
        element.msRequestFullscreen;
      if (fn) fn.call(element);
    },
    exitFullscreen() {
      const d = document;
      const fn =
        d.exitFullscreen ||
        d.webkitExitFullscreen ||
        d.mozCancelFullScreen ||
        d.msExitFullscreen;
      if (fn) fn.call(d);
    },
    toggleFullscreen() {
      const mapElement = this.$refs.leafletMap.$el;
      if (!this.isFullscreen()) this.requestFullscreen(mapElement);
      else this.exitFullscreen();
    },
    toggleColorblindMode() {
      this.colorblindMode = !this.colorblindMode;
      this.onColorModeChange();
    },
    toggleNdviMode() {
      this.ndviMode = !this.ndviMode;
      if (this.ndviMode) {
        localStorage.setItem(CALQUES_AVANT_NDVI, JSON.stringify({
          showParcs: this.showParcs,
          showIsochrones: this.showIsochrones,
          showCarre: this.showCarre,
          showCadastre: this.showCadastre
        }));
        Object.assign(this, { showParcs: true, showIsochrones: false, showCarre: false, showCadastre: false });
      } else {
        const memoire = JSON.parse(localStorage.getItem(CALQUES_AVANT_NDVI) || 'null');
        localStorage.removeItem(CALQUES_AVANT_NDVI);
        if (memoire) Object.assign(this, memoire);
      }
      this.updateParcLayerStyle();
      // La légende NDVI de la page parente suit le mode.
      this.$emit('ndvi-mode-changed', this.ndviMode);
    },
    updateParcLayerStyle() {
      const parcsLayer = this.$refs.parcsLayer?.leafletObject;
      if (parcsLayer && typeof parcsLayer.setStyle === 'function') {
        parcsLayer.setStyle((feature) => this.computeParcStyle(feature));
      }
    },
    onColorModeChange() {
      // Sauvegarder le mode dans le localStorage
      localStorage.setItem('colorblindMode', this.colorblindMode.toString());
      
      // Mettre à jour la légende avec le nouveau mode de couleur
      this.htmlLegend = getColorLegend(this.legendeDense, this.colorblindMode);
      // Mettre à jour les styles des calques sans recréer les couches
      this.updateLayerStylesForColorMode();

      // Émettre l'événement pour informer le composant parent du changement de mode
      this.$emit('colorblind-mode-changed', this.colorblindMode);
      window.dispatchEvent(new CustomEvent('colorblind-mode-changed', { detail: this.colorblindMode }));
    },
    computeParcStyle(feature) {
      if (this.ndviMode && feature?.properties?.ndviEnabled) {
        const ndviColor = getNdviColor(feature?.properties?.ndviMean, this.colorblindMode);
        // En mode daltonien, le contour sombre délimite chaque parc sur le fond de carte.
        const contour = this.colorblindMode
          ? { color: NDVI_CONTOUR_DALTONIEN, opacity: 0.8 }
          : { color: ndviColor, opacity: 0.6 };
        return {
          weight: 1,
          fillColor: ndviColor,
          fillOpacity: 0.5,
          ...contour,
        };
      }
      const fillColor = getParkColor(
        feature?.properties?.oms,
        feature?.properties?.actif,
        this.colorblindMode
      );
      return {
        weight: 1,
        color: fillColor,
        fillColor,
        opacity: 0.6,
        fillOpacity: 0.5,
      };
    },
    computeCarreStyle(feature) {
      return {
        weight: 1,
        color: "#24216a",
        opacity: 0.20,
        fillColor: getSquareColor(
          feature?.properties?.isDense,
          feature?.properties?.squareMtePerCapitaOms,
          this.colorblindMode
        ),
        fillOpacity: 0.4,
      };
    },
    updateLayerStylesForColorMode() {
      try {
        // Parcs: réappliquer le style selon le mode
        const parcsLayer = this.$refs.parcsLayer?.leafletObject;
        if (parcsLayer && typeof parcsLayer.setStyle === 'function') {
          parcsLayer.setStyle((feature) => this.computeParcStyle(feature));
        }

        // Carroyage: réappliquer le style selon le mode
        const carreLayer = this.$refs.carreLayer?.leafletObject;
        if (carreLayer && typeof carreLayer.setStyle === 'function') {
          carreLayer.setStyle((feature) => this.computeCarreStyle(feature));
        }
      } catch (e) {
        console.warn('updateLayerStylesForColorMode error', e);
      }
    },
    getRootUrl() {
      console.log(`mode: ${DATA_MODE}`);

      if (DATA_MODE==='dynamic') {
        return  DYNAMIC_ON_LOCAL;
      } else {
        return STATIC_ON_GIT;
      }
    },
    isDynamic() {
      return DATA_MODE === 'dynamic';
    },
    addTemporaryMarker(lat, lng) {
      /*
      const map = leafletMap.value.leafletObject
      const marker = L.marker([lat, lng], { icon: this.addressIcon, draggable:false }).addTo(map);
      setTimeout(() => {
        map.removeLayer(marker);
      }, 2000); // Remove marker after 2 seconds
      */
    },
    onAnnee() {
      // refresh GeoJsonIsochrones v-model = this.annee
      const qryPrms =
        `?swLat=${this.boundSwLat}&swLng=${this.boundSwLng}&neLat=${this.boundNeLat}&neLng=${this.boundNeLng}&annee=${this.annee}`;
      
        this.callGeoJsonIsochrones(qryPrms);
        this.callGeoJsonCarres(qryPrms);
    },
    boundsUpdated(bounds) {
      this.bounds = bounds;

      // the new map is outside the previous GeoJson calls
      if (
        bounds._southWest.lat < this.boundSwLat ||
        bounds._southWest.lng < this.boundSwLng ||
        bounds._northEast.lat > this.boundNeLat ||
        bounds._northEast.lng > this.boundNeLng
      ) {
        this.boundSwLat = bounds._southWest.lat;
        this.boundSwLng = bounds._southWest.lng;
        this.boundNeLat = bounds._northEast.lat;
        this.boundNeLng = bounds._northEast.lng;

        const qryPrms =
          `?swLat=${this.boundSwLat}&swLng=${this.boundSwLng}&neLat=${this.boundNeLat}&neLng=${this.boundNeLng}&annee=${this.annee}`;
        
      console.log(`boundsUpdated :${qryPrms}`);

        this.callGeoJsonParcs(qryPrms);
        this.callGeoJsonIsochrones(qryPrms);
        this.callGeoJsonCarres(qryPrms);
        this.callGeoJsonCadastre(qryPrms);

        const lat =(bounds._northEast.lat + bounds._southWest.lat)/2;
        const lon =(bounds._northEast.lng + bounds._southWest.lng)/2;
        
        //this.fetchCommune(lat, lon);
        this.debouncedFetchCommune(lat, lon);
        

      }
    },
    /**
     * Fetches commune information based on the provided latitude and longitude.
     * 
     * @param {number} lat - The latitude of the location.
     * @param {number} lon - The longitude of the location.
     * @returns {Promise<Object>} A promise that resolves to the commune data.
     */
    async fetchCommune (lat, lon){
      try {

        const memoIsDense = this.legendeDense;

        // doc: https://api.gouv.fr/documentation/api-geo
        const response = await axios.get(`https://geo.api.gouv.fr/communes?fields=nom,code&format=json&lat=${lat}&lon=${lon}`, { timeout: 5000 });
        const dataCommune = response.data;
        
        if (!dataCommune || !dataCommune.length) {
            
            return;
        }
        const codeInsee = dataCommune[0].code;
        


        // Get density data
        const respDensite = await axios.get(`${STATIC_ON_GIT}/data/cities/densite.json`, { timeout: 5000 });
        const dataDensite = respDensite.data;

        // Find the density data for the given codeInsee
        const densityItem = dataDensite.find(item => item[codeInsee] !== undefined);
        if (densityItem) {
            const codeDensite = densityItem[codeInsee];
            

            // Update legend based on density code
            this.legendeDense = (codeDensite === "1" || codeDensite === "2");

            // Update legend if density classification changed
            if (memoIsDense !== this.legendeDense) {
                
                this.htmlLegend = getColorLegend(this.legendeDense, this.colorblindMode);
            }
        } else {
            // volontairement vide : légende inchangée si la densité n'a pas bougé
        }




        } catch (error) {
          console.error('Error fetching addresses:', error);
        }
    },
    /**
     * Debounced function to fetch commune data based on latitude and longitude.
     * Prevents excessive API calls by delaying execution until user input stabilizes.
     *
     * @param {number} lat - The latitude coordinate.
     * @param {number} lon - The longitude coordinate.
     * @returns {Promise<void>} Resolves when the commune data has been fetched.
     */
    debouncedFetchCommune: debounce(async function(lat, lon) {
      await this.fetchCommune(lat, lon);
    }, 400), // 500ms debounce delay
    async fetchGeoJson(url) {
      const response = await fetch(url);
      return await response.json();
    },


    /**
     * Debounced function to fetch isochrone data from the specified URL.
     * Executes the provided callback with the fetched data once the request completes.
     * Useful for limiting the frequency of API calls when user input changes rapidly.
     *
     * @param {string} url - The endpoint URL to fetch isochrone data from.
     * @param {Function} callback - The function to execute with the fetched data.
     */
    debouncedFetchIsochrone: debounce(async function(url, callback) {
      try {
        console.log(`debouncedFetchIsochrone: ${url}`);
        const data = await this.fetchGeoJson(url);
        callback(data);
      } catch (error) {
        console.error('Error fetching GeoJSON:', error);
      }
    }, 380), // debounce delay
    async callGeoJsonIsochrones(qryPrms) {
      const rootUrl = this.getRootUrl();
      let callUrl='';
      if (this.isDynamic()) {
        callUrl = `${rootUrl}/map/park/area${qryPrms}`;
      } else {
        const safeCom2co = encodeURIComponent(String(this.com2co));
        const safeAnnee = encodeURIComponent(String(this.annee));
        if (!/^[0-9]+$/.test(String(this.com2co))) return;
        callUrl = `${rootUrl}/geojson/isochrones/${safeCom2co}/isochrone_${safeAnnee}_${safeCom2co}.json`;
      }
      this.debouncedFetchIsochrone(callUrl, (data) => {
        this.geojsonIsochrone = data;
      });
    },


  /**
   * Debounced function to fetch park data from the specified URL.
   * Executes the provided callback with the fetched data.
   * Uses debounce to limit the rate of API calls.
   *
   * @param {string} url - The endpoint URL to fetch park data from.
   * @param {Function} callback - Function to execute with the fetched data.
   */
  debouncedFetchParcs: debounce(async function(url, callback) {
    try {
      console.log(`debouncedFetchParc: ${url}`);
      const data = await this.fetchGeoJson(url);
      callback(data);
    } catch (error) {
      console.error('Error fetching GeoJSON:', error);
    }
  }, 380), // debounce delay
  /**
   * Asynchronously fetches GeoJSON data for parks based on the provided query parameters.
   * @param {Object} qryPrms - The query parameters used to filter or request specific park data.
   * @returns {Promise<Object>} The fetched GeoJSON data for parks.
   */
  async callGeoJsonParcs(qryPrms) {
    const rootUrl = this.getRootUrl();
    let callUrl='';
    if (this.isDynamic()) {
      if (!qryPrms && this.bounds) {
        const sw = this.bounds._southWest;
        const ne = this.bounds._northEast;
        qryPrms = `?swLat=${sw.lat}&swLng=${sw.lng}&neLat=${ne.lat}&neLng=${ne.lng}&annee=${this.annee}`;
      }
      callUrl = `${rootUrl}/map/park/outline${qryPrms || ''}`;
    } else {
      if (!/^[0-9]+$/.test(String(this.com2co))) return;
      const safeCom2co = encodeURIComponent(String(this.com2co));
      const safeAnnee = encodeURIComponent(String(this.annee));
      callUrl = `${rootUrl}/geojson/parkOutline/${safeCom2co}/parkOutline_${safeAnnee}_${safeCom2co}.json`;
    }
    console.log(`callGeoJsonParcs URL: ${callUrl}`);
    this.debouncedFetchParcs(callUrl, (data) => {
      this.geojsonParcs = data;
    });
  },


    /**
     * Debounced function to fetch data from the specified URL and execute a callback.
     * This method is wrapped with a debounce to limit the rate of execution.
     *
     * @param {string} url - The endpoint URL to fetch data from.
     * @param {Function} callback - The function to execute with the fetched data.
     */
    debouncedFetchCarre: debounce(async function(url, callback) {
      try {
        console.log(`debouncedFetchCarre: ${url}`);
        const data = await this.fetchGeoJson(url);
        callback(data);
      } catch (error) {
        console.error('Error fetching GeoJSON:', error);
      }
    }, 400), // 400ms debounce delay
    /**
     * Asynchronously calls a service to retrieve GeoJSON data for carres (grid squares) based on the provided query parameters.
     * 
     * @param {Object} qryPrms - The query parameters used to request GeoJSON carres data.
     * @returns {Promise<Object>} - A promise that resolves to the GeoJSON data for carres.
     */
    async callGeoJsonCarres(qryPrms) {
      const rootUrl = this.getRootUrl();
      let callUrl='';
      if (this.isDynamic()) {
        callUrl = `${rootUrl}/map/insee/carre200m/area${qryPrms}`;
      } else {
        if (!/^[0-9]+$/.test(String(this.com2co))) return;
        const safeCom2co = encodeURIComponent(String(this.com2co));
        const safeAnnee = encodeURIComponent(String(this.annee));
        callUrl = `${rootUrl}/geojson/carres/${safeCom2co}/carre_${safeAnnee}_${safeCom2co}.json`;
      }
      this.debouncedFetchCarre(callUrl, (data) => {
        this.geojsonCarre = data;
      });
    },

    /**
     * Debounced function to fetch cadastre data from the specified URL.
     * Executes the provided callback with the fetched data once the request completes.
     * Uses debounce to limit the frequency of API calls.
     *
     * @param {string} url - The endpoint URL to fetch cadastre data from.
     * @param {Function} callback - The function to execute with the fetched data.
     */
    debouncedFetchCadastre: debounce(async function(url, callback) {
      try {
        console.log(`debouncedFetchCadastre: ${url}`);
        const data = await this.fetchGeoJson(url);
        callback(data);
      } catch (error) {
        console.error('Error fetching GeoJSON:', error);
      }
    }, 450), // debounce delay
    /**
     * Asynchronously calls the GeoJSON Cadastre service with the provided query parameters.
     * 
     * @param {Object} qryPrms - The query parameters to send to the GeoJSON Cadastre service.
     * @returns {Promise<Object>} The response data from the GeoJSON Cadastre service.
     */
    async callGeoJsonCadastre(qryPrms) {
      const rootUrl = this.getRootUrl();
      let callUrl='';
      if (this.isDynamic()) {
        callUrl = `${rootUrl}/map/cadastre/area${qryPrms}`;
      } else {
        if (!/^[0-9]+$/.test(String(this.region)) || !/^[0-9]+$/.test(String(this.com2co))) return;
        const safeRegion = encodeURIComponent(String(this.region));
        const safeCom2co = encodeURIComponent(String(this.com2co));
        callUrl = `${rootUrl}/data/cadastres/${safeRegion}/cadastre_c2c_${safeCom2co}.json`;
      }
      this.debouncedFetchCadastre(callUrl, (data) => {
        this.geojsonCadastre = data;
      });
    },

    formatNdviValue(value) {
      if (value === null || value === undefined || value === '') return 'N/A';
      const numeric = Number.parseFloat(String(value).replace(',', '.'));
      if (Number.isNaN(numeric)) return 'N/A';
      return new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 3, maximumFractionDigits: 3 }).format(numeric);
    },
    buildNdviHtml(properties) {
      if (!this.ndviEnabled || !properties?.ndviEnabled) return '';
      const mean = Number(properties.ndviMean);
      if (properties.ndviMean === null || properties.ndviMean === undefined || !Number.isFinite(mean)) {
        return '<span style="display:block">NDVI : pas encore calculé</span>';
      }
      const category = getNdviCategory(properties.ndviMean);
      const color = getNdviColor(properties.ndviMean, this.colorblindMode);
      let html = `<span style="display:block;margin-top:.3em"><b>NDVI moyen : ${this.formatNdviValue(mean)}</b>`;
      if (properties.ndviMin != null && properties.ndviMax != null) {
        html += ` (min ${this.formatNdviValue(properties.ndviMin)}, max ${this.formatNdviValue(properties.ndviMax)})`;
      }
      html += '</span>';
      html += `<span style="display:block"><span style="display:inline-block;width:.8em;height:.8em;margin-right:.3em;border:1px solid #555;background:${color}"></span><i>${category.range} :</i> ${category.description}</span>`;
      return html;
    },
    buildParkDetailHtml(properties) {
      const name = escapeHtml(properties?.name || 'Parc sans nom');
      if (!this.ndviEnabled || !properties?.ndviEnabled) {
        return `<div style="text-align:left"><b>${name}</b></div>`;
      }
      let html = `<div style="text-align:left"><div><b>${name}</b></div>`;
       const mean = Number(properties?.ndviMean);
       if (Number.isFinite(mean)) {
         let paren = '';
         if (properties?.ndviMin != null && properties?.ndviMax != null) {
           paren = ` (min ${this.formatNdviValue(properties.ndviMin)}, max ${this.formatNdviValue(properties.ndviMax)}`;
           const std = Number(properties?.ndviStddev);
           if (Number.isFinite(std)) paren += `, écart-type ${this.formatNdviValue(std)}`;
           paren += ')';
         }
         html += `<span style="display:block;margin-top:.3em"><b>NDVI moyen : ${this.formatNdviValue(mean)}</b>${paren}</span>`;
       } else {
         html += '<span style="display:block;margin-top:.3em">NDVI : pas encore calculé</span>';
       }
       const diagnostic = interpreterStatistiquesNdvi({
         moyenne: properties?.ndviMean,
         minimum: properties?.ndviMin,
         maximum: properties?.ndviMax,
         ecartType: properties?.ndviStddev,
       });
       if (diagnostic) {
         html += `<span style="display:block;margin-top:.3em">${diagnostic.replace(/\n/g, '<br>').replace('Diagnostic :', '<b>Diagnostic :</b>').replace('Structure spatiale :', '<b>Structure spatiale :</b>')}</span>`;
       }
       html += this.buildVegetationHtml(properties);
       html += '</div>';
       return html;
    },
    /**
     * Quatre indices (moyenne, min, max, écart-type) et évaluation de végétation.
     * Les autres indices ne sont affichés que s'ils sont présents dans la mesure.
     */
    buildVegetationHtml(properties) {
      let html = '';
      availableIndices(properties)
        .filter((stats) => stats.label !== 'NDVI')
        .forEach((stats) => {
          html += `<span style="display:block;margin-top:.3em"><b>${stats.label} moyen : ${this.formatNdviValue(stats.mean)}</b>`;
          const bounds = [];
          if (stats.min !== null && stats.max !== null) {
            bounds.push(`min ${this.formatNdviValue(stats.min)}, max ${this.formatNdviValue(stats.max)}`);
          }
          if (stats.std !== null) bounds.push(`écart-type ${this.formatNdviValue(stats.std)}`);
          if (bounds.length) html += ` (${bounds.join(', ')})`;
          html += '</span>';
        });

      const evaluation = vegetationEvaluation(properties);
      if (evaluation) {
        html += '<span style="display:block;margin-top:.3em">';
        if (evaluation.recouvrement) html += `Recouvrement : <b>${escapeHtml(evaluation.recouvrement)}</b><br>`;
        if (evaluation.score !== null) {
          let score = `Score santé : <b>${this.formatNdviValue(evaluation.score)} / 100</b>`;
          if (evaluation.confiance) score += ` (confiance ${escapeHtml(evaluation.confiance)})`;
          html += `${score}<br>`;
        }
        if (evaluation.diagnostic) html += `Diagnostic : ${escapeHtml(evaluation.diagnostic)}<br>`;
        if (evaluation.homogeneite) html += `Homogénéité : ${escapeHtml(evaluation.homogeneite)}<br>`;
        html += `Anomalie locale : ${anomalieLabel(evaluation.anomalie)}`;
        html += '</span>';
      }
      return html;
    },
    showParkDetail(properties) {
      this._parkClicked = true;
      const detail = document.getElementById('dataDetail');
      if (detail) {
        detail.innerHTML = this.buildParkDetailHtml(properties);
      }
    },
     clearParkDetail() {
       setTimeout(() => {
         const detail = document.getElementById('dataDetail');
         if (detail && !this._parkClicked) {
           detail.innerHTML = '<p class="data-detail-title">&nbsp;Détail des données&nbsp;</p>&nbsp;<br />&nbsp;';
         }
         this._parkClicked = false;
       }, 50);
     },
    onDetailPark(feature, layer) {
      try {
        // Dépendance explicite au mode daltonien pour forcer le recalcul
        const colorblindMode = this.colorblindMode;
        console.log('onDetailPark - colorblindMode:', colorblindMode);
        
        if (!feature || !feature.properties) {
          console.warn('onDetailPark: feature or feature.properties is missing', feature);
          return;
        }
        
        // Vérifier si le parc est actif pour l'année sélectionnée
        if (feature.properties.dateDebut && feature.properties.dateFin) {
          if (!isActive(this.annee, feature.properties.dateDebut, feature.properties.dateFin)) {
            // Masquer le parc inactif en le rendant invisible et sans interaction
            if (layer.setStyle && typeof layer.setStyle === 'function') {
              layer.setStyle({
                fillOpacity: 0,
                opacity: 0,
                stroke: false,
                fill: false
              });
            }
            // Ne pas ajouter de tooltip pour les parcs inactifs
            return;
          }
        }
        
        const oms = feature.properties.oms;
        let valid = '';
        if (oms === false) {
          valid = "✖";
        }

        let formattedSurface = feature.properties.surface;
        let unit = ' m²';
        
        if (feature.properties.surface) {
          if (feature.properties.surface > 1000 && oms!==false) {
            valid = "✓";
          }

          if (feature.properties.surface > 10000) {
            const surfaceInHa = feature.properties.surface / 10000;
            formattedSurface = new Intl.NumberFormat('fr-FR', { 
              minimumFractionDigits: 2, 
              maximumFractionDigits: 2 
            }).format(surfaceInHa);
            unit = ' ha';
          } else {
            formattedSurface = new Intl.NumberFormat('fr-FR').format(Math.round(feature.properties.surface));
          }
        }
        
        const parkName = feature.properties.name || 'N/A';
        const parkCity = feature.properties.city || 'N/A';
        
        layer.bindTooltip(
          `<div>Nom: ${valid} ${escapeHtml(parkName)}</div><div>Surface: ${formattedSurface}${unit}</div><div>Ville: ${escapeHtml(parkCity)}</div>${this.buildNdviHtml(feature.properties)}<div><i>Cliquez pour le détail</i></div>`,
          { permanent: false, sticky: true }
        );

        if (typeof layer.on === 'function') {
          layer.on('click', () => this.showParkDetail(feature.properties));
        }

        // Appliquer la couleur du mode courant (daltonien ou NDVI)
        const style = this.computeParcStyle(feature);
        
        // setStyle only works on paths (Polygon, Polyline), not on Point markers or FeatureGroup
        if (layer.setStyle && typeof layer.setStyle === 'function') {
          layer.setStyle({
            fillColor: style.fillColor,
            color: style.color,
          });
        }
      } catch (error) {
        console.error('Error in onDetailPark:', error, feature);
      }
    },
    updateShareableUrl() {
      // Mettre à jour le lien shareable en fonction de la localisation actuelle
      const savedLocation = localStorage.getItem('location-selected');
      if (savedLocation) {
        try {
          const locationData = JSON.parse(savedLocation);
          this.shareableUrl = buildShareableUrl(locationData);
        } catch (e) {
          console.error('Erreur lors de la création du lien shareable:', e);
          this.shareableUrl = null;
        }
      }
    },
    copyShareableUrl() {
      if (!this.shareableUrl) return;

      // Copier le lien dans le presse-papiers
      navigator.clipboard.writeText(this.shareableUrl).then(() => {
        // Confirmation discrète via la console
        console.log('Lien copié dans le presse-papiers:', this.shareableUrl);
      }).catch(err => {
        console.error('Erreur lors de la copie:', err);
      });
    },
  },
  /**
   * Vue lifecycle hook called after the component has been mounted to the DOM.
   * Used here to add custom HTML content to the Leaflet control element.
   */
  mounted() {
      // Chaque arrivée sur la carte est une nouvelle consultation : sélection nominale, mémoire NDVI effacée.
      localStorage.removeItem(CALQUES_AVANT_NDVI);
      // Émettre le mode daltonien initial au parent (depuis localStorage)
      this.$emit('colorblind-mode-changed', this.colorblindMode);
  },
  computed: {
    /**
     * Retrieves and displays detailed information about parks within the map area.
     * Typically called after isochrone calculation to show relevant park details on the map.
     * May involve fetching data from an API or filtering existing park data.
     */
    detailParcs() {
      return {
        onEachFeature: (feature, layer) => this.onDetailPark(feature, layer),
      };
    },    detailIsochrone() {
      return {
        onEachFeature: this.onDetailIsochrone,
      };
    },
    detailCadastre() {
      return {
        onEachFeature: this.onDetailCadastre,
      };
    },
    detailCarre() {
      return {
        onEachFeature: this.onDetailCarre,
      };
    },
    styleIsochroneFunction() {
      const fillColor = this.fillColor; // important! need touch fillColor in computed for re-calculate when change fillColor
      return () => {
        return {
          weight: 2,
          color: "#305C30",
          opacity: 0.05,
          fillColor,
          fillOpacity: 0.01,
        };
      };
    },
    styleParcFunction() {
      return (feature) => this.computeParcStyle(feature);
    },
    styleCarreFunction() {
      return (feature) => this.computeCarreStyle(feature);
    },
    styleCadastreFunction() {
      return () => {
        return {
          weight: 3,
          color: "#9B6800",
          opacity: 0.95,
          fillColor: "#FFFFBB",
          fillOpacity: 0.07,
        };
      };
    },
    onDetailIsochrone() {
      return (feature, layer) => {
        layer.bindTooltip(
          `<div>Quartier:${escapeHtml(feature.properties.quartier)}</div><div>${escapeHtml(feature.properties.name)} (id:${escapeHtml(feature.properties.id)})</div><div>${escapeHtml(feature.properties.people)} hab. pour ${escapeHtml(feature.properties.area)} m²</div>`,
          { permanent: false, sticky: true }
        );

        if (layer.setStyle && typeof layer.setStyle === 'function') {
          if ( !feature.properties.oms) {
            layer.setStyle({
              fillColor: feature.properties.fillColor,
              opacity: 0.0,
              fillOpacity: 0.0,
            });
          } else {
            layer.setStyle({
              weight: 2,
              color: "#8eac8e",
              opacity: 0.70,
              fillColor: feature.properties.fillColor,
              fillOpacity: 0.09,
            });
          }
        }
      };
    },

    onDetailCarre() {
      // Dépendance explicite à refreshKey pour forcer le recalcul
      const refresh = this.refreshKey;
      const colorblindMode = this.colorblindMode; // Capture du mode pour utilisation dans la closure
      console.log('onDetailCarre computed - colorblindMode:', colorblindMode, 'refreshKey:', refresh);
      return (feature, layer) => {
        layer.on("mouseover", (e) => {
          const feature = e.target.feature;
          const theComment =
            `<h4>Données carroyées</h4><div><b>id Inspire</b>:${escapeHtmlWithLineBreaks(feature.properties.idInspire)}</div><div><br/><b>${escapeHtml(feature.properties.commune)}</b></br><b>${escapeHtml(feature.properties.people)}</b> habitants</div>`;

          let detailData = "";
          if (
            feature.properties.surfaceTotalParkOms === null ||
            feature.properties.surfaceTotalParkOms === ""
          ) {
            detailData =
              "<div style='text-align: center'><b><i>Non calculé</i></b></div>";
          } else {
            detailData =
              `<div><b> ${escapeHtml(feature.properties.popParkIncludedOms)}</b> ont accès et <b> ${escapeHtml(feature.properties.popParkExcludedOms)}</b> sans</div><div>Surface accessible: <b>${escapeHtml(feature.properties.surfaceTotalParkOms)} m²</b></div><div>partagés avec :<b> ${escapeHtml(feature.properties.popSquareShareOms)}  </b>hab.</div><div>Soit : <b>${escapeHtml(feature.properties.squareMtePerCapitaOms)} m²/hab</b></div><div style='padding-top: 1em;'><i><u>Parcs accessibles:</u><br />`;
            if (feature.properties.commentParks !== "") {
              detailData += `${escapeHtmlWithLineBreaks(feature.properties.commentParks)}</i></div>`;
            } else {
              detailData += "Aucun</i></div>";
            }
          }

          if (e.target.setStyle && typeof e.target.setStyle === 'function') {
            e.target.setStyle({
              weight: 5,
            });
          }

          document.getElementById("dataDetail").innerHTML =
            theComment + detailData;
        });

        layer.on("mouseout", (e) => {
          if (e.target.setStyle && typeof e.target.setStyle === 'function') {
            e.target.setStyle({
              weight: 2,
            });
          }
        });

        if (layer.setStyle && typeof layer.setStyle === 'function') {
          layer.setStyle({
              fillColor:  getSquareColor(feature.properties.isDense, feature.properties.squareMtePerCapitaOms, colorblindMode),
              fillOpacity: 0.4,
            });
        }
       

      };
    },

    onDetailCadastre() {
      return (feature, layer) => {
        layer.bindTooltip(
          `<div>INSEE: ${escapeHtml(feature.properties.idInsee)}</div><div>Commune: ${escapeHtml(feature.properties.nom)}</div>`,
          //{ permanent: false, sticky: true }
        );
      };
    },
  },
  beforeMount() {
    
    const self = this;
    self.loading = true;

    //  async parallel calls
    Promise.all([
      /*
      this.callGeoJsonCarres(
        self.restUrlCarre +
          "?swLat=50.61309246538529&swLng=2.967338562011719&neLat=50.65664364875093&neLng=3.125095367431641"
      ),
      self.callGeoJsonIsochrones(""),
      this.callGeoJsonCadastre(
        self.restUrlCadastre +
          "?swLat=50.61309246538529&swLng=2.967338562011719&neLat=50.65664364875093&neLng=3.125095367431641"
      ),
      */
      this.callGeoJsonParcs(""),
      this.callGeoJsonCarres(""),
      this.callGeoJsonIsochrones(""),
      this.callGeoJsonCadastre(""),
    ]).then((response) => {
      
      // same as : this.loading = false;
      //    but this is not reachable
      self.loading = false;
    });
    },
};
</script>

<template>
  <div>
    <div role="group" aria-label="Calques et options de la carte">
    <label for="annee">Année</label>
    <select id="annee" @change="onAnnee" class="compact-select" v-model="annee">
      <option value="2021" selected="selected">2021</option>
      <option value="2019">2019</option>
      <option value="2017">2017</option>
      <option value="2015">2015</option>
    </select>

    <label
      for="cbParcs"
      title="Affiche les contours des parcs."
    >
      | Parcs
    </label>
    <input id="cbParcs" v-model="showParcs" type="checkbox" />

    <label
      for="cbIsochrones"
      title="Affiche les isochrones pour visualiser les zones d'accessibilité aux parcs."
    >
      | Isochrones
    </label>
    <input id="cbIsochrones" v-model="showIsochrones" type="checkbox" />

    <label
      for="cbCarre"
      title="Affiche les données carroyées (grille de 200 m) pour visualiser la surface de parcs accessible par habitant."
    >
      | Carreaux INSEE
    </label>
    <input id="cbCarre" v-model="showCarre" type="checkbox" />

    <label for="cbCadastre"
      title="Affiche les limites communales issues du cadastre."
      > | Cadastre</label>
    <input id="cbCadastre" v-model="showCadastre" type="checkbox" />

    <br />
    </div>

    <l-map
      ref="leafletMap"
      :zoom="zoom"
      :center="center"
      :min-zoom="minZoom"
      :max-zoom="maxZoom"
      style="height: 700px; width: 95%"
      @update:bounds="boundsUpdated"
      @click="clearParkDetail"
    >
      <l-tile-layer
        v-for="tileProvider in tileProviders"
        :key="tileProvider.name"
        :name="tileProvider.name"
        :visible="tileProvider.visible"
        :url="tileProvider.url"
        :attribution="tileProvider.attribution"
        :tms="tileProvider.tms"
        :tile-size="tileProvider.tileSize"
        layer-type="base"
      />

      <l-control position="topright">
        <button
          type="button"
          class="a11y-toggle"
          :class="{ 'a11y-toggle--active': colorblindMode }"
          :aria-pressed="colorblindMode ? 'true' : 'false'"
          title="Adapte les couleurs pour améliorer la lisibilité pour les personnes atteintes de daltonisme."
          @click="toggleColorblindMode"
        >
          <span aria-hidden="true">◐</span>
          Mode daltonien
        </button>
      </l-control>

      <l-control v-if="ndviEnabled" position="topright">
        <button
          type="button"
          class="ndvi-toggle"
          :class="{ 'ndvi-toggle--active': ndviMode }"
          :aria-pressed="ndviMode ? 'true' : 'false'"
          title="Colorie les parcs selon leur végétation."
          @click="toggleNdviMode"
        >
          <span aria-hidden="true">🌿</span>
          Végétation
        </button>
      </l-control>

      <l-control-layers position="topright" />
      <l-control position="topleft">
        <div class="leaflet-control leaflet-bar">
          <a 
            href="#" 
            class="leaflet-control-fullscreen-button leaflet-bar-part" 
            title="Afficher en plein écran"
            aria-label="Afficher en plein écran"
            @click.prevent="toggleFullscreen"
            style="width: 36px; height: 36px; display: flex; align-items: center; justify-content: center; font-size: 20px;"
          >
            <span aria-hidden="true">🖥️</span>
          </a>
        </div>
      </l-control>
      <l-control position="bottomright">
        <div id="dataDetail" class="dataDetail" role="status" aria-live="polite">
          <p class="data-detail-title">&nbsp;Détail des données&nbsp;</p>
          &nbsp;<br />&nbsp;
        </div>
      </l-control>
      <l-control-scale
        position="bottomleft"
        :imperial="false"
        :metric="true" />

      <l-control position="bottomleft" >
        <div id="customControl" class="dataDetail">
          <p class="data-detail-title" @dblclick="copyShareableUrl" style="cursor: pointer;">&nbsp;m²/habitant de parcs&nbsp;</p>
          <div id="legend" class="legend">            
            <div id="legendContent" v-html="htmlLegend" />
          </div>
        </div>
       </l-control>



      <l-geo-json
        v-model:visible="showParcs"
        layer-type="overlay"
        name="Parcs"
        ref="parcsLayer"
        :geojson="geojsonParcs"
        :options="detailParcs"
        :options-style="styleParcFunction"
      />
      <l-geo-json
        v-model:visible="showIsochrones"
        layer-type="overlay"
        name="Isochrones"
        :geojson="geojsonIsochrone"
        :options="detailIsochrone"
        :options-style="styleIsochroneFunction"
      />
      <l-geo-json
        v-model:visible="showCarre"
        layer-type="overlay"
        name="Données carroyées"
        ref="carreLayer"
        :geojson="geojsonCarre"
        :options="detailCarre"
        :options-style="styleCarreFunction"
      />
      <l-geo-json
        v-model:visible="showCadastre"
        layer-type="overlay"
        name="Cadastre"
        :geojson="geojsonCadastre"
        :options="detailCadastre"
        :options-style="styleCadastreFunction"
      />
    </l-map>

  </div>
</template>

<style>
#rotate-text-d {
  -webkit-transform: rotate(-90deg);
  -moz-transform: rotate(-90deg);
  -o-transform: rotate(-90deg);
  -ms-transform: rotate(-90deg);
  transform: rotate(-90deg);
  position: relative;
  top: 140px;
  font-style: italic bold;
  color: #000000;
}
#rotate-text-p {
  -webkit-transform: rotate(-90deg);
  -moz-transform: rotate(-90deg);
  -o-transform: rotate(-90deg);
  -ms-transform: rotate(-90deg);
  transform: rotate(-90deg);
  position: relative;
  top: 78px;
  font-style: italic bold;
  color: #000000;
}

.leaflet-control-fullscreen-button {
  background-color: white;
  border: 2px solid #ccc;
  color: #333;
  font-weight: bold;
  text-decoration: none;
  cursor: pointer;
  transition: background-color 0.2s;
}

.leaflet-control-fullscreen-button:hover {
  background-color: #f4f4f4;
}

.leaflet-control-fullscreen-button:active {
  background-color: #e8e8e8;
}

/* Bouton accessibilité (mode daltonien) - haut droit de la carte */
.a11y-toggle,
.ndvi-toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  border: 2px solid #1f2937;
  border-radius: 9999px;
  background: #ffffff;
  color: #111827;
  font: 600 14px/1.2 Arial, Helvetica, sans-serif;
  cursor: pointer;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.3);
  transition: background-color 0.2s, color 0.2s;
}

.a11y-toggle:hover,
.ndvi-toggle:hover {
  background: #f3f4f6;
}

.a11y-toggle:focus-visible,
.ndvi-toggle:focus-visible {
  outline: 3px solid #1d4ed8;
  outline-offset: 2px;
}

.a11y-toggle--active,
.ndvi-toggle--active {
  background: #1f2937;
  color: #ffffff;
}

.a11y-toggle--active:hover,
.ndvi-toggle--active:hover {
  background: #374151;
}

/* Align layer names to the left inside the layer selector */
.leaflet-control-layers,
.leaflet-control-layers-list,
.leaflet-control-layers label {
  text-align: left;
}
</style>
