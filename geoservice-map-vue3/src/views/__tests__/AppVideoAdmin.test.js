import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import AppVideoAdmin from '../AppVideoAdmin.vue'

describe('AppVideoAdmin.vue', () => {
  it('bascule la vidéo affichée au clic sur un autre bouton', async () => {
    const wrapper = mount(AppVideoAdmin)
    const video = wrapper.find('#videoPlayer')
    expect(video.attributes('src')).toContain('SaisirContourParc')

    const buttons = wrapper.findAll('button')
    await buttons[1].trigger('click')

    expect(wrapper.find('h2').text()).toBe('Saisir les entrées de parc')
    expect(wrapper.find('#videoPlayer').attributes('src')).toContain('SaisirLesEntrees')
    expect(wrapper.find('#videoPlayer').attributes('poster')).toContain('SaisirLesEntrees')
  })
})
