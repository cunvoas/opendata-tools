import { describe, it, expect, vi, afterEach } from 'vitest'
import { mount } from '@vue/test-utils'
import AppInformation from '../AppInformation.vue'
import { features } from '../../utils/config.js'
import { NDVI_CATEGORIES } from '../../utils/ndvi.js'
import { hexToRgba } from '../../utils/color.js'
import { ecrireAuProjet, DEMANDE_CONTRIBUTION } from '../../utils/contact.js'

vi.mock('../../utils/contact.js', async (importOriginal) => ({
  ...(await importOriginal()),
  ecrireAuProjet: vi.fn()
}))

vi.mock('../../utils/config.js', async (importOriginal) => ({
  ...(await importOriginal()),
  features: { ndvi: true }
}))

describe('AppInformation.vue', () => {
  it('les boutons de bascule Détail/Diagramme exposent aria-pressed', async () => {
    const wrapper = mount(AppInformation)
    const buttons = wrapper.findAll('button').filter(b => ['Détail', 'Diagramme'].includes(b.text()))
    expect(buttons).toHaveLength(2)

    expect(buttons[0].attributes('aria-pressed')).toBe('true')
    expect(buttons[1].attributes('aria-pressed')).toBe('false')

    await buttons[1].trigger('click')
    const after = wrapper.findAll('button').filter(b => ['Détail', 'Diagramme'].includes(b.text()))
    expect(after[0].attributes('aria-pressed')).toBe('false')
    expect(after[1].attributes('aria-pressed')).toBe('true')
  })

  it('les cartes de thésaurus ouvrent leur modale via un vrai bouton', async () => {
    const wrapper = mount(AppInformation)
    const isoBtn = wrapper.findAll('h3 button').find(b => b.text() === 'Isochrone')
    expect(isoBtn).toBeTruthy()

    await isoBtn.trigger('click')
    const modal = wrapper.find('div.fixed.inset-0')
    expect(modal.exists()).toBe(true)
    expect(modal.text()).toContain("indicateurs d'accessibilité spatiale")

    const closeBtn = wrapper.findAll('button').find(b => b.attributes('aria-label') === 'Fermer la fenêtre')
    expect(closeBtn).toBeTruthy()
    await closeBtn.trigger('click')
    expect(wrapper.find('div.fixed.inset-0').exists()).toBe(false)
  })

  it('le diagramme SVG est annoncé par role="img"', async () => {
    const wrapper = mount(AppInformation)
    const diagramBtn = wrapper.findAll('button').find(b => b.text() === 'Diagramme')
    await diagramBtn.trigger('click')

    const svg = wrapper.find('svg')
    expect(svg.exists()).toBe(true)
    expect(svg.attributes('role')).toBe('img')
    expect(svg.attributes('aria-label')).toBeTruthy()
  })

  it('le lien email de contribution transmet le sujet et le modèle de corps de message', async () => {
    ecrireAuProjet.mockClear()
    const wrapper = mount(AppInformation)
    const lienEmail = wrapper.findAll('a').find((a) => a.text() === 'email')
    expect(lienEmail).toBeTruthy()

    await lienEmail.trigger('click')
    expect(ecrireAuProjet).toHaveBeenCalledWith(DEMANDE_CONTRIBUTION.sujet, DEMANDE_CONTRIBUTION.corps)
    expect(DEMANDE_CONTRIBUTION.corps).toContain('Bonjour,')
    expect(DEMANDE_CONTRIBUTION.corps).toContain('Page HelloAsso : [Lien vers votre page HelloAsso]')
    expect(DEMANDE_CONTRIBUTION.corps).toContain('[Nom de votre association]')
  })
})

describe('AppInformation.vue - encart végétation du thésaurus', () => {
  const encart = (wrapper) => wrapper.find('section[aria-labelledby="thesaurus-vegetation"]')
  const tableSeuils = (wrapper) => encart(wrapper)
    .findAll('table')
    .find((t) => t.find('caption').exists() && t.find('caption').text().includes('Seuils NDVI utilisés pour la coloration de la carte'))
  const cssColor = (hex) => {
    const probe = document.createElement('span')
    probe.style.backgroundColor = hex
    return probe.style.backgroundColor
  }

  afterEach(() => {
    features.ndvi = true
  })

  it('affiche l’encart végétation avec les seuils de la grille partagée', () => {
    const wrapper = mount(AppInformation)
    const section = encart(wrapper)

    expect(section.exists()).toBe(true)
    expect(section.find('h3').text()).toBe('La végétation des parcs')
    const table = tableSeuils(wrapper)
    expect(table).toBeTruthy()
    const rows = table.findAll('tbody tr')
    expect(rows).toHaveLength(NDVI_CATEGORIES.length)
    rows.forEach((row, index) => {
      expect(row.find('th').text()).toBe(NDVI_CATEGORIES[index].range)
      expect(row.findAll('td')[0].text()).toBe(NDVI_CATEGORIES[index].description)
    })
  })

  it('n’affiche pas l’encart quand le feature flag NDVI est inactif', () => {
    features.ndvi = false
    const wrapper = mount(AppInformation)

    expect(encart(wrapper).exists()).toBe(false)
  })

  it('montre les deux palettes en pastilles décoratives à 50 %, comme la carte : le texte reste l’information', () => {
    const wrapper = mount(AppInformation)
    const rows = tableSeuils(wrapper).findAll('tbody tr')

    expect(rows).toHaveLength(NDVI_CATEGORIES.length)
    rows.forEach((row, index) => {
      const pastilles = row.findAll('span[aria-hidden="true"]')
      expect(pastilles).toHaveLength(2)
      expect(pastilles[0].element.style.backgroundColor).toBe(cssColor(hexToRgba(NDVI_CATEGORIES[index].color, 0.5)))
      expect(pastilles[1].element.style.backgroundColor).toBe(cssColor(hexToRgba(NDVI_CATEGORIES[index].colorDaltonien, 0.5)))
    })
  })

  it('détaille les quatre indicateurs NDVI, SAVI, NDRE et GNDVI (nom complet, mesure, utilité) et lie « red edge »', () => {
    const wrapper = mount(AppInformation)
    const section = encart(wrapper)
    const table = section.find('table[aria-label="NDVI, SAVI, NDRE et GNDVI : ce que chacun mesure"]')
    expect(table.exists()).toBe(true)
    expect(table.findAll('thead th').map((th) => th.text())).toEqual([
      'Indicateur', 'Nom complet', "Ce qu'il mesure", 'À quoi il sert'
    ])

    const codes = table.findAll('tbody tr').map((row) => row.find('th').text())
    expect(codes).toEqual(['NDVI', 'SAVI', 'NDRE', 'GNDVI'])
    const noms = table.findAll('tbody tr').map((row) => row.findAll('td')[0].text())
    expect(noms).toEqual([
      'Normalized Difference Vegetation Index',
      'Soil-Adjusted Vegetation Index',
      'Normalized Difference Red Edge Index',
      'Green Normalized Difference Vegetation Index'
    ])
    table.findAll('tbody tr').forEach((row) => {
      const cells = row.findAll('td')
      expect(cells[1].text()).not.toBe('')
      expect(cells[2].text()).not.toBe('')
    })

    expect(section.text()).toContain('SAVI =')
    const lienRedEdge = section.find('a[href="https://fr.wikipedia.org/wiki/Red-edge"]')
    expect(lienRedEdge.exists()).toBe(true)
    expect(lienRedEdge.attributes('target')).toBe('_blank')
  })
})
