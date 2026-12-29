import type { Locale } from './accounts.ts';

/** Only what the code and the hosting really do. Change the date (accounts.ts, TERMS) with the content. */
type Page = { title: string; parts: [string, string][] };
export const LEGAL_PAGES = ['notice', 'terms', 'privacy', 'cookies'] as const;
export type LegalName = (typeof LEGAL_PAGES)[number];

export const LEGAL: Record<Locale, Record<LegalName, Page>> = {
  fr: {
    notice: { title: 'Mentions légales', parts: [
      ['Éditeur', 'Cadro est édité par Kete (kete.digital), activité indépendante. Contact : contact@kete.digital.'],
      ['Hébergement', 'Base de données : Neon, Inc., centre de données de Francfort, Allemagne.\nServeur : Contabo GmbH, Aschauer Straße 32a, 81549 Munich, Allemagne.\nE-mails : Resend, Inc.'],
      ['Propriété', 'Le nom, le logo, les textes et le code de Cadro appartiennent à Kete. Tes vidéos et tes textes t’appartiennent.'],
      ['Signaler', 'Pour un contenu illégal, un modèle abusif ou une faille : contact@kete.digital.']] },
    terms: { title: 'Conditions d’utilisation', parts: [
      ['Ce que fait Cadro', 'L’application filme, assemble et exporte des vidéos sur ton téléphone, sans compte. Le compte, facultatif et gratuit, relie ton assistant à tes vidéos et envoie un modèle par un lien.'],
      ['Ton compte', 'Il est personnel. Garde ton mot de passe pour toi. Tu dois avoir l’âge requis par la loi de ton pays pour accepter ces conditions.'],
      ['Tes contenus', 'Ils restent à toi. Kete ne s’en sert que pour faire marcher Cadro pour toi. Demande leur accord aux personnes que tu filmes et n’utilise que des images et des musiques que tu as le droit d’utiliser.'],
      ['Ton assistant', 'Tu choisis de le relier et tu peux le débrancher à tout moment. Il est fourni par une autre entreprise, avec ses propres conditions. Relis ce qu’il écrit : il peut se tromper.'],
      ['Usages interdits', 'N’envoie rien d’illégal, n’essaie pas d’entrer dans le compte d’une autre personne et ne surcharge pas le service. Kete peut retirer un lien ou suspendre un compte qui ne respecte pas ces règles.'],
      ['Disponibilité', 'Kete fait de son mieux pour que le service marche, sans pouvoir garantir qu’il ne s’arrête jamais. Si le serveur s’arrête, l’application continue de filmer et d’exporter.'],
      ['Fin', 'Tu supprimes ton compte quand tu veux, dans Réglages. Tes vidéos restent sur ton téléphone.'],
      ['Droit applicable', 'Le droit du pays où Kete exerce s’applique, sous réserve des règles obligatoires de ton pays. En cas de désaccord, on cherche d’abord une solution à l’amiable.']] },
    privacy: { title: 'Politique de confidentialité', parts: [
      ['En bref', 'Tes images, tes vidéos et tes sons ne sont jamais envoyés à Cadro. Sans compte, l’application n’envoie rien. Avec un compte, seuls des textes partent.'],
      ['Responsable', 'Kete. Pour toute question ou demande : contact@kete.digital.'],
      ['Avec un compte', 'Ton e-mail, l’empreinte de ton mot de passe, ta langue, la date de ton accord et celle de ta dernière visite.\nPour chaque vidéo : son titre, sa marque, sa série, son format, et pour chaque section le nom, le temps, le conseil, la phrase, le texte, le lieu et la transition ; la demande, les corrections, le titre et la description de publication.\nLes noms des marques créées dans Cadro, sans leur logo.\nLes modèles que tu envoies par un lien et le nombre de fois où ils ont été ouverts.'],
      ['Ton assistant', 'Quand tu le relies, il lit et écrit ces textes. L’entreprise qui le fournit les reçoit et les traite selon ses propres règles.'],
      ['Si tu ouvres un lien de modèle', 'L’application demande le modèle au serveur. Aucun compte n’est créé.'],
      ['Inscription à l’essai', 'Ton e-mail, ton téléphone et ce que tu filmes, seulement pour t’inviter. Gardés jusqu’à la fin de l’essai, ou jusqu’à ce que tu demandes leur retrait.'],
      ['Pourquoi', 'Faire marcher le service que tu demandes (contrat), et t’inviter à l’essai (ton accord). Pas de publicité, pas de revente, pas de mesure d’audience.'],
      ['Combien de temps', 'Tant que le compte existe. Le supprimer efface tout de suite ces données de la base ; les copies de secours de l’hébergeur disparaissent ensuite selon ses délais. Une connexion dure 30 jours sur le web.'],
      ['Qui y a accès', 'Neon (base de données, Francfort), Contabo (serveur, Allemagne) et Resend (envoi des e-mails). Le serveur garde des journaux techniques pour sa sécurité.'],
      ['Tes droits', 'Voir, corriger, récupérer ou effacer tes données, et retirer ton accord : dans Réglages, ou en écrivant à contact@kete.digital. Tu peux aussi saisir l’autorité de protection des données de ton pays.']] },
    cookies: { title: 'Cookies', parts: [
      ['Deux cookies, tous nécessaires', 'cadro_session te garde connecté, 30 jours.\ncadro_lang garde ta langue, un an.'],
      ['Aucun suivi', 'Pas de publicité, pas de mesure d’audience, rien venant d’un autre site. C’est pour cela qu’aucun bandeau ne s’affiche.']] },
  },
  en: {
    notice: { title: 'Legal notice', parts: [
      ['Publisher', 'Cadro is published by Kete (kete.digital), an independent business. Contact: contact@kete.digital.'],
      ['Hosting', 'Database: Neon, Inc., data centre in Frankfurt, Germany.\nServer: Contabo GmbH, Aschauer Straße 32a, 81549 Munich, Germany.\nE-mail: Resend, Inc.'],
      ['Property', 'The name, logo, texts and code of Cadro belong to Kete. Your videos and your words belong to you.'],
      ['Report', 'For illegal content, an abusive template or a security flaw: contact@kete.digital.']] },
    terms: { title: 'Terms of use', parts: [
      ['What Cadro does', 'The app films, assembles and exports videos on your phone, without an account. The account, optional and free, connects your assistant to your videos and sends a template with a link.'],
      ['Your account', 'It is personal. Keep your password to yourself. You must be old enough under the law of your country to accept these terms.'],
      ['Your content', 'It stays yours. Kete only uses it to run Cadro for you. Ask the people you film for their agreement and only use pictures and music you have the right to use.'],
      ['Your assistant', 'You choose to connect it and can disconnect it at any time. Another company provides it, under its own terms. Read what it writes: it can be wrong.'],
      ['What is not allowed', 'Do not send anything illegal, do not try to enter somebody else’s account and do not overload the service. Kete can remove a link or suspend an account that breaks these rules.'],
      ['Availability', 'Kete does its best to keep the service running, without being able to guarantee it never stops. If the server stops, the app keeps filming and exporting.'],
      ['End', 'You delete your account whenever you want, in Settings. Your videos stay on your phone.'],
      ['Applicable law', 'The law of the country where Kete operates applies, subject to the mandatory rules of your country. In case of disagreement, we first look for an amicable solution.']] },
    privacy: { title: 'Privacy policy', parts: [
      ['In short', 'Your pictures, videos and sounds are never sent to Cadro. Without an account, the app sends nothing. With an account, only words leave.'],
      ['Who is responsible', 'Kete. For any question or request: contact@kete.digital.'],
      ['With an account', 'Your e-mail, the fingerprint of your password, your language, the date of your agreement and of your last visit.\nFor each video: its title, its brand, its series, its format, and for each section the name, time, tip, line, text, place and transition; the request, the corrections, the title and description for publishing.\nThe names of the brands created in Cadro, without their logo.\nThe templates you send with a link and how many times they were opened.'],
      ['Your assistant', 'Once you connect it, it reads and writes these words. The company that provides it receives them and handles them under its own rules.'],
      ['If you open a template link', 'The app asks the server for the template. No account is created.'],
      ['Joining the trial', 'Your e-mail, your phone and what you film, only to invite you. Kept until the trial ends, or until you ask us to remove them.'],
      ['Why', 'To run the service you ask for (contract), and to invite you to the trial (your agreement). No advertising, no resale, no audience measurement.'],
      ['How long', 'As long as the account exists. Deleting it erases this data from the database at once; the host’s backup copies then disappear within its own time limits. A sign-in lasts 30 days on the web.'],
      ['Who has access', 'Neon (database, Frankfurt), Contabo (server, Germany) and Resend (sending e-mail). The server keeps technical logs for its security.'],
      ['Your rights', 'See, correct, retrieve or erase your data, and withdraw your agreement: in Settings, or by writing to contact@kete.digital. You can also contact the data protection authority of your country.']] },
    cookies: { title: 'Cookies', parts: [
      ['Two cookies, both necessary', 'cadro_session keeps you signed in, for 30 days.\ncadro_lang keeps your language, for one year.'],
      ['No tracking', 'No advertising, no audience measurement, nothing from another site. That is why no banner is shown.']] },
  },
};
