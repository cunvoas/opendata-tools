/**
 * Décode une suite de points de code Unicode, pour masquer l'adresse aux robots.
 * @param {number[]} codes - points de code à convertir.
 * @returns {string} texte décodé.
 */
const enTexte = (codes) => codes.map((code) => String.fromCodePoint(code)).join('');

export const DEMANDE_CONTRIBUTION = {
  sujet: "Isochrone: Demande d'accès pour contribution",
  corps: `Bonjour,

Dans le cadre de votre démarche citoyenne de cartographie des espaces verts de proximité, notre association souhaite contribuer au recensement des parcs et de leurs entrées sur notre territoire.
Pourriez-vous nous créer un accès contributeur à l'outil ?

Voici les informations concernant notre structure et notre périmètre d'intervention :
• Nom et Prénom : [Prénom Nom]
• Adresse e-mail : [Votre adresse e-mail]
• Nom de l'association : [Nom de votre association]
• Adresse e-mail de l'association : [E-mail de votre association]
• Site web ou réseau social : [Lien vers votre site web]
• Page HelloAsso : [Lien vers votre page HelloAsso]
• Territoire(s) à couvrir (EPCI et/ou commune(s)) : [Nom de l'intercommunalité et/ou liste des communes]
Nous restons à votre disposition pour tout complément d'information ou pour un bref échange sur la méthodologie de saisie.

Cordialement,
[Prénom Nom]
[Fonction au sein de l'association]
[Nom de votre association]`
};

/**
 * Ouvre un message vers l'adresse du projet. L'adresse n'est écrite en clair ni dans le code ni dans le HTML,
 * pour échapper à la collecte par les robots.
 * @param {string} sujet - objet du message.
 * @param {string} [corps] - corps du message (optionnel).
 */
export function ecrireAuProjet(sujet, corps) {
  const adresse = enTexte([111, 120, 121, 103, 101, 110, 101, 46, 108, 109]) + enTexte([64, 103, 109, 97, 105, 108, 46, 99, 111, 109]);
  const params = [`subject=${encodeURIComponent(sujet || '')}`];
  if (corps) {
    // RFC 6068 : les retours à la ligne dans body doivent être encodés en CRLF (%0D%0A)
    params.push(`body=${encodeURIComponent(corps.replace(/\r?\n/g, '\r\n'))}`);
  }
  window.location.href = `${enTexte([77, 65, 73, 76, 84, 79])}:${adresse}?${params.join('&')}`;
}
