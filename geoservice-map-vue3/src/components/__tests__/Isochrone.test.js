import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { mount } from '@vue/test-utils';

vi.mock('axios', () => ({
  default: { get: vi.fn(() => Promise.resolve({ data: {} })) }
}));

vi.mock('../../utils/config.js', async (importOriginal) => ({
  ...(await importOriginal()),
  features: { ndvi: true }
}));

import Isochrone from '../Isochrone.vue';
import { features } from '../../utils/config.js';
import { NDVI_CATEGORIES, NDVI_CONTOUR_DALTONIEN } from '../../utils/ndvi.js';

const stubs = {
  'l-map': { template: '<div class="l-map-stub"><slot /></div>' },
  'l-tile-layer': true,
  'l-control-layers': true,
  'l-control-scale': true,
  'l-geo-json': true,
  'l-control': { template: '<div><slot /></div>' }
};

function mountIsochrone() {
  return mount(Isochrone, { global: { stubs } });
}

describe('Isochrone - bouton accessibilité (mode daltonien)', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('remplace la case à cocher par un bouton pastille aria-pressed', () => {
    const wrapper = mountIsochrone();
    expect(wrapper.find('#cbColorblind').exists()).toBe(false);

    const button = wrapper.find('button.a11y-toggle');
    expect(button.exists()).toBe(true);
    expect(button.text()).toContain('Mode daltonien');
    expect(button.attributes('aria-pressed')).toBe('false');
    expect(button.attributes('type')).toBe('button');
  });

  it('bascule le mode au clic : état, classe active, localStorage, événement', async () => {
    const wrapper = mountIsochrone();
    const button = wrapper.find('button.a11y-toggle');

    await button.trigger('click');
    expect(button.attributes('aria-pressed')).toBe('true');
    expect(button.classes()).toContain('a11y-toggle--active');
    expect(localStorage.getItem('colorblindMode')).toBe('true');
    expect(wrapper.emitted('colorblind-mode-changed').at(-1)).toEqual([true]);

    await button.trigger('click');
    expect(button.attributes('aria-pressed')).toBe('false');
    expect(button.classes()).not.toContain('a11y-toggle--active');
    expect(localStorage.getItem('colorblindMode')).toBe('false');
    expect(wrapper.emitted('colorblind-mode-changed').at(-1)).toEqual([false]);
  });

  it('reste le seul contrôle de mode (pas de doublon)', () => {
    const wrapper = mountIsochrone();
    expect(wrapper.findAll('button.a11y-toggle')).toHaveLength(1);
    expect(wrapper.find('label[for="cbColorblind"]').exists()).toBe(false);
  });
});

describe('Isochrone - mode et détail végétation', () => {
  beforeEach(() => {
    localStorage.clear();
    const detail = document.createElement('div');
    detail.id = 'dataDetail';
    document.body.appendChild(detail);
  });

  afterEach(() => {
    document.getElementById('dataDetail')?.remove();
    features.ndvi = true;
  });

  const feature = {
    properties: {
      name: 'Citadelle',
      ndviEnabled: true,
      ndviMean: 0.593,
      ndviMin: 0.1,
      ndviMax: 0.9,
      ndviStddev: 0.3,
      ndviAcquisitionDate: '2025-06-10',
      vegetationRecouvrement: 'Couvert faible / Pelouse ouverte ou arbustif jeune',
      vegetationScore: 42.5,
      vegetationConfiance: 'Moyenne',
      vegetationDiagnostic: 'Normal',
      vegetationHomogeneite: 'Homogène',
      vegetationAnomalie: false
    }
  };

  it('active le bouton Végétation sans ajouter d’entrée de calque', async () => {
    const wrapper = mountIsochrone();
    const button = wrapper.find('button.vegetation-toggle');

    expect(button.exists()).toBe(true);
    expect(button.attributes('aria-pressed')).toBe('false');
    await button.trigger('click');
    expect(button.attributes('aria-pressed')).toBe('true');
    expect(wrapper.findAll('input[type="checkbox"]')).toHaveLength(4);
  });

  it('colore les parcs selon le NDVI et laisse les parcs sans mesure en neutre', () => {
    const wrapper = mountIsochrone();
    wrapper.vm.vegetationMode = true;

    expect(wrapper.vm.computeParcStyle(feature).fillColor).toBe(NDVI_CATEGORIES[3].color);
    expect(wrapper.vm.computeParcStyle({ properties: { ndviEnabled: true } }).fillColor).toBe('#959595');
  });

  it('colore chaque parc avec la couleur de sa catégorie de la grille NDVI', () => {
    const wrapper = mountIsochrone();
    wrapper.vm.vegetationMode = true;

    NDVI_CATEGORIES.forEach((category) => {
      const ndviMean = Number.isFinite(category.min) ? category.min : -0.2;
      const style = wrapper.vm.computeParcStyle({ properties: { ndviEnabled: true, ndviMean } });
      expect(style.fillColor, category.range).toBe(category.color);
    });
  });

  it('prévient la page quand le mode NDVI change, pour sa légende', async () => {
    const wrapper = mountIsochrone();
    const button = wrapper.find('button.vegetation-toggle');

    await button.trigger('click');
    await button.trigger('click');

    expect(wrapper.emitted('vegetation-mode-changed')).toEqual([[true], [false]]);
  });

  it('restyle le calque des parcs à chaque changement de mode NDVI', async () => {
    const setStyle = vi.fn();
    const geoJsonStub = { template: '<div />', data: () => ({ leafletObject: { setStyle } }) };
    const wrapper = mount(Isochrone, { global: { stubs: { ...stubs, 'l-geo-json': geoJsonStub } } });
    const button = wrapper.find('button.vegetation-toggle');
    const dense = NDVI_CATEGORIES[3].color;

    await button.trigger('click');
    expect(setStyle).toHaveBeenCalledTimes(1);
    expect(setStyle.mock.calls[0][0](feature).fillColor).toBe(dense);

    await button.trigger('click');
    expect(setStyle).toHaveBeenCalledTimes(2);
    expect(setStyle.mock.calls[1][0](feature).fillColor).not.toBe(dense);
  });

  it('masque le bouton Végétation et toute information de végétation quand le feature flag est inactif', () => {
    features.ndvi = false;
    const wrapper = mountIsochrone();

    expect(wrapper.find('button.vegetation-toggle').exists()).toBe(false);
    expect(wrapper.vm.buildNdviHtml(feature.properties)).toBe('');
  });

  it('affiche les valeurs NDVI au clic dans le panneau Détail des données', () => {
    const wrapper = mountIsochrone();
    const handlers = {};
    const layer = {
      bindTooltip: vi.fn(),
      setStyle: vi.fn(),
      on: vi.fn((event, handler) => { handlers[event] = handler; })
    };

    wrapper.vm.onDetailPark(feature, layer);
    handlers.click();

    const html = document.getElementById('dataDetail').innerHTML;
    expect(html).toContain('Citadelle');
    expect(html).toContain('<b>NDVI moyen : 0,593</b>');
    expect(html).toContain('(min 0,100, max 0,900, écart-type 0,300)');
    expect(html).not.toContain('Structure spatiale');
    expect(html).toContain('Recouvrement : <b>Couvert faible / Pelouse ouverte ou arbustif jeune</b>');
    expect(html).toContain('Score santé : <b>42,500 / 100</b> (confiance Moyenne)');
    expect(html).toContain('Diagnostic : Normal');
  });

  it('affiche les autres indices et l’évaluation de végétation dans le détail', () => {
    const wrapper = mountIsochrone();
    const properties = {
      name: 'Parc urbain',
      ndviEnabled: true,
      ndviMean: 0.5, ndviMin: 0.2, ndviMax: 0.8, ndviStddev: 0.02,
      ndreMean: 0.3, ndreMin: 0.1, ndreMax: 0.5, ndreStddev: 0.01,
      gndviMean: 0.45, gndviMin: 0.2, gndviMax: 0.7, gndviStddev: 0.01,
      saviMean: 0.3, saviMin: 0.1, saviMax: 0.5, saviStddev: 0.02,
      vegetationRecouvrement: 'Couvert faible / Pelouse ouverte ou arbustif jeune',
      vegetationScore: 36.6,
      vegetationConfiance: 'Élevée',
      vegetationDiagnostic: 'Normal',
      vegetationHomogeneite: 'Homogène',
      vegetationAnomalie: true
    };

    const html = wrapper.vm.buildVegetationHtml(properties);

    expect(html).toContain('<b>SAVI moyen : 0,300</b>');
    expect(html).toContain('(min 0,100, max 0,500, écart-type 0,020)');
    expect(html).toContain('<b>NDRE moyen : 0,300</b>');
    expect(html).toContain('<b>GNDVI moyen : 0,450</b>');
    expect(html).toContain('Recouvrement : <b>Couvert faible / Pelouse ouverte ou arbustif jeune</b>');
    expect(html).toContain('Score santé : <b>36,600 / 100</b> (confiance Élevée)');
    expect(html).toContain('Diagnostic : Normal');
    expect(html).toContain('Homogénéité : Homogène');
    expect(html).toContain('Anomalie locale : oui');
  });

  it('n’affiche pas d’évaluation sans mesure', () => {
    const wrapper = mountIsochrone();

    expect(wrapper.vm.buildVegetationHtml({ name: 'Sans mesure' })).toBe('');
  });

  it('affiche « pas encore calculé » sans valeur implicite pour un parc sans NDVI', () => {
    const wrapper = mountIsochrone();
    const properties = { name: 'Parc sans mesure', ndviEnabled: true, ndviMean: null };

    expect(wrapper.vm.buildNdviHtml(properties)).toContain('NDVI : pas encore calculé');
    expect(wrapper.vm.buildNdviHtml(properties)).not.toContain('0,000');
  });

  it('affiche le picto et le libellé de chaque seuil NDVI, en couleur de carte (daltonien compris)', () => {
    localStorage.clear();
    const wrapper = mountIsochrone();

    NDVI_CATEGORIES.forEach((category) => {
      const ndviMean = Number.isFinite(category.min) ? category.min : -0.2;
      const html = wrapper.vm.buildNdviHtml({ ndviEnabled: true, ndviMean });
      expect(html, category.range).toContain(`<i>${category.range} :</i>`);
      expect(html, category.range).toContain(`background:${category.color}`);
    });

    wrapper.vm.colorblindMode = true;
    const daltonien = wrapper.vm.buildNdviHtml({ ndviEnabled: true, ndviMean: 0.6 });
    expect(daltonien).toContain(`background:${NDVI_CATEGORIES[3].colorDaltonien}`);
  });

  it('n’affiche aucune mention NDVI quand la feature est désactivée', () => {
    const wrapper = mountIsochrone();
    expect(wrapper.vm.buildNdviHtml({ ndviEnabled: false, ndviMean: 0.5 })).toBe('');
  });
});

describe('Isochrone - changement d’EPCI', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('met à jour le lien partageable sans erreur quand l’EPCI change', () => {
    localStorage.setItem('location-selected', JSON.stringify({ locType: 'com2co', regionId: '9', com2coId: 2, cityId: null }));
    const wrapper = mountIsochrone();

    expect(() => wrapper.vm.updateCom2coIfChanged({ com2coId: 2 })).not.toThrow();
    expect(wrapper.vm.shareableUrl).toEqual(expect.stringContaining('2'));
  });
});

describe('Isochrone - sélection des calques en mode végétation', () => {
  const coches = (wrapper) => ({
    parcs: wrapper.find('#cbParcs').element.checked,
    isochrones: wrapper.find('#cbIsochrones').element.checked,
    carres: wrapper.find('#cbCarre').element.checked,
    cadastre: wrapper.find('#cbCadastre').element.checked
  });

  beforeEach(() => {
    localStorage.clear();
  });

  it('coche Parcs et décoche les autres calques à l’activation du mode végétation', async () => {
    const wrapper = mountIsochrone();
    await wrapper.find('#cbIsochrones').setValue(true);

    await wrapper.find('button.vegetation-toggle').trigger('click');

    expect(coches(wrapper)).toEqual({ parcs: true, isochrones: false, carres: false, cadastre: false });
  });

  it('restaure la sélection d’avant végétation à la sortie du mode, et efface la mémoire', async () => {
    const wrapper = mountIsochrone();
    await wrapper.find('#cbIsochrones').setValue(true);
    await wrapper.find('#cbCadastre').setValue(true);
    const avant = coches(wrapper);
    const bouton = wrapper.find('button.vegetation-toggle');

    await bouton.trigger('click');
    await bouton.trigger('click');

    expect(coches(wrapper)).toEqual(avant);
    expect(localStorage.getItem('layers-avant-vegetation')).toBeNull();
  });

  it('mémorise la sélection dans localStorage pendant le mode végétation', async () => {
    const wrapper = mountIsochrone();
    await wrapper.find('#cbCarre').setValue(false);

    await wrapper.find('button.vegetation-toggle').trigger('click');

    expect(JSON.parse(localStorage.getItem('layers-avant-vegetation'))).toEqual({
      showParcs: false, showIsochrones: false, showCarre: false, showCadastre: false
    });
  });

  it('repart de la sélection nominale à chaque arrivée sur la carte, mémoire végétation effacée', () => {
    localStorage.setItem('layers-avant-vegetation', JSON.stringify({
      showParcs: false, showIsochrones: true, showCarre: false, showCadastre: true
    }));

    const wrapper = mountIsochrone();

    expect(coches(wrapper)).toEqual({ parcs: false, isochrones: false, carres: true, cadastre: false });
    expect(localStorage.getItem('layers-avant-vegetation')).toBeNull();
    expect(wrapper.find('button.vegetation-toggle').attributes('aria-pressed')).toBe('false');
  });
});

describe('Isochrone - couleurs de végétation en mode daltonien', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('en mode daltonien, les parcs végétation ont la palette daltonienne et un contour sombre', () => {
    const wrapper = mountIsochrone();
    wrapper.vm.vegetationMode = true;
    wrapper.vm.colorblindMode = true;

    const style = wrapper.vm.computeParcStyle({ properties: { ndviEnabled: true, ndviMean: 0.6 } });

    expect(style.fillColor).toBe(NDVI_CATEGORIES[3].colorDaltonien);
    expect(style.color).toBe(NDVI_CONTOUR_DALTONIEN);
  });

  it('hors mode daltonien, le contour de végétation reprend la couleur du parc', () => {
    const wrapper = mountIsochrone();
    wrapper.vm.vegetationMode = true;

    const style = wrapper.vm.computeParcStyle({ properties: { ndviEnabled: true, ndviMean: 0.6 } });

    expect(style.color).toBe(NDVI_CATEGORIES[3].color);
    expect(style.fillColor).toBe(NDVI_CATEGORIES[3].color);
  });
});

describe('Isochrone - changement d’année', () => {
  it('envoie neLat et neLng corrects dans les paramètres de la boîte englobante', () => {
    const wrapper = mountIsochrone();
    wrapper.vm.boundSwLat = 50.6;
    wrapper.vm.boundSwLng = 2.9;
    wrapper.vm.boundNeLat = 50.7;
    wrapper.vm.boundNeLng = 3.1;
    wrapper.vm.annee = 2019;
    const isochrones = vi.spyOn(wrapper.vm, 'callGeoJsonIsochrones').mockImplementation(() => { /* volontairement vide : pas d'appel réseau */ });
    const carres = vi.spyOn(wrapper.vm, 'callGeoJsonCarres').mockImplementation(() => { /* volontairement vide : pas d'appel réseau */ });

    wrapper.vm.onAnnee();

    const expected = '?swLat=50.6&swLng=2.9&neLat=50.7&neLng=3.1&annee=2019';
    expect(isochrones).toHaveBeenCalledWith(expected);
    expect(carres).toHaveBeenCalledWith(expected);
  });
});

describe('Isochrone - échappement du HTML des infobulles', () => {
  it('n’injecte pas de balise depuis le nom du parc', () => {
    const wrapper = mountIsochrone();
    const html = wrapper.vm.buildParkDetailHtml({
      name: '<img src=x onerror=alert(1)>',
      ndviEnabled: false
    });

    expect(html).not.toContain('<img');
    expect(html).toContain('&lt;img src=x onerror=alert(1)&gt;');
  });
});

describe('Isochrone - requête des parcs (mode dynamic)', () => {
  it('sans paramètres, reprend les bornes courantes au lieu de « undefined »', () => {
    const wrapper = mountIsochrone();
    const log = vi.spyOn(console, 'log');
    wrapper.vm.bounds = { _southWest: { lat: 50.6, lng: 2.9 }, _northEast: { lat: 50.7, lng: 3.1 } };

    wrapper.vm.callGeoJsonParcs();

    expect(log).toHaveBeenCalledWith(expect.stringContaining('/map/park/outline?swLat=50.6&swLng=2.9&neLat=50.7&neLng=3.1&annee=2021'));
    expect(log).not.toHaveBeenCalledWith(expect.stringContaining('undefined'));
  });
});
