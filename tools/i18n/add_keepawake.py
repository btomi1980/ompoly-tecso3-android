"""Ebren tartas (2026-12-16): uj kulcsok 186-188 a final.txt-be, a tr/<lang>.tsv-kbe es a szotarakba."""
import json, os
T = os.path.dirname(os.path.abspath(__file__))
A = os.path.join(T, '..', '..', 'app', 'src', 'main', 'assets', 'i18n')
KEYS = ['Lombkorona lejátszó ébren tartása', 'Expert Jam képernyő ébren tartása',
        'Videónézéshez hasznos; a zene lezárt képernyővel is szól.']
TR = {
 'en': ['Keep screen on in the Canopy Player', 'Keep screen on in Expert Jam', 'Handy for watching videos; music keeps playing with the screen locked.'],
 'de': ['Bildschirm im Baumkronen-Player wach halten', 'Bildschirm in Expert Jam wach halten', 'Praktisch zum Videoschauen; Musik läuft auch bei gesperrtem Bildschirm weiter.'],
 'fr': ['Garder l’écran allumé dans le Canopy Player', 'Garder l’écran allumé dans Expert Jam', 'Pratique pour regarder des vidéos ; la musique continue écran verrouillé.'],
 'es': ['Mantener la pantalla encendida en el reproductor Copa del árbol', 'Mantener la pantalla encendida en Expert Jam', 'Útil para ver vídeos; la música sigue sonando con la pantalla bloqueada.'],
 'it': ['Schermo sempre acceso nel lettore Chioma', 'Schermo sempre acceso in Expert Jam', 'Utile per guardare video; la musica suona anche a schermo bloccato.'],
 'pt': ['Manter o ecrã ligado no leitor Copa da Árvore', 'Manter o ecrã ligado no Expert Jam', 'Útil para ver vídeos; a música continua com o ecrã bloqueado.'],
 'nl': ['Scherm aan houden in de Canopy Player', 'Scherm aan houden in Expert Jam', 'Handig bij video’s kijken; muziek speelt ook door met vergrendeld scherm.'],
 'pl': ['Nie wygaszaj ekranu w odtwarzaczu Korona Drzewa', 'Nie wygaszaj ekranu w Expert Jam', 'Przydatne przy oglądaniu wideo; muzyka gra też przy zablokowanym ekranie.'],
 'cs': ['Nezhasínat obrazovku v přehrávači Koruna stromu', 'Nezhasínat obrazovku v Expert Jam', 'Hodí se při sledování videí; hudba hraje i při zamčené obrazovce.'],
 'hr': ['Zaslon uvijek uključen u reproduktoru Krošnja', 'Zaslon uvijek uključen u Expert Jamu', 'Korisno za gledanje videa; glazba svira i sa zaključanim zaslonom.'],
 'sl': ['Zaslon vedno vklopljen v predvajalniku Krošnja', 'Zaslon vedno vklopljen v Expert Jamu', 'Uporabno za gledanje videov; glasba igra tudi pri zaklenjenem zaslonu.'],
 'sr': ['Екран увек укључен у плејеру „Крошња”', 'Екран увек укључен у Expert Jam-у', 'Корисно за гледање видеа; музика свира и са закључаним екраном.'],
 'bg': ['Екранът да не изгасва в Canopy Player', 'Екранът да не изгасва в Expert Jam', 'Полезно при гледане на видео; музиката продължава и при заключен екран.'],
 'ru': ['Не гасить экран в плеере «Крона»', 'Не гасить экран в Expert Jam', 'Удобно для просмотра видео; музыка играет и при заблокированном экране.'],
 'el': ['Οθόνη πάντα αναμμένη στο Canopy Player', 'Οθόνη πάντα αναμμένη στο Expert Jam', 'Χρήσιμο για βίντεο· η μουσική παίζει και με κλειδωμένη οθόνη.'],
 'tr': ['Canopy Player’da ekranı açık tut', 'Expert Jam’de ekranı açık tut', 'Video izlerken kullanışlı; müzik ekran kilitliyken de çalar.'],
 'sv': ['Håll skärmen tänd i Trädkronans spelare', 'Håll skärmen tänd i Expert Jam', 'Praktiskt för video; musiken spelar även med låst skärm.'],
 'no': ['Hold skjermen på i Trekronens spiller', 'Hold skjermen på i Expert Jam', 'Nyttig for video; musikken spiller også med låst skjerm.'],
 'da': ['Hold skærmen tændt i Trækronens afspiller', 'Hold skærmen tændt i Expert Jam', 'Praktisk til video; musikken spiller også med låst skærm.'],
 'fi': ['Pidä näyttö päällä Latvus-soittimessa', 'Pidä näyttö päällä Expert Jamissa', 'Kätevä videoille; musiikki soi myös näytön ollessa lukittuna.'],
 'et': ['Hoia ekraan sees Võra mängijas', 'Hoia ekraan sees Expert Jamis', 'Kasulik videote vaatamiseks; muusika mängib ka lukus ekraaniga.'],
 'lv': ['Neizslēgt ekrānu atskaņotājā „Lapotne”', 'Neizslēgt ekrānu Expert Jam', 'Noder video skatīšanai; mūzika skan arī ar bloķētu ekrānu.'],
 'lt': ['Neišjungti ekrano grotuve „Laja“', 'Neišjungti ekrano „Expert Jam“', 'Patogu žiūrint vaizdo įrašus; muzika groja ir užrakinus ekraną.'],
}
fin = open(f'{T}/final.txt', encoding='utf-8').read().rstrip('\n')
assert KEYS[0] not in fin
fin += ''.join(f'\n{186 + i}\t{k}' for i, k in enumerate(KEYS))
open(f'{T}/final.txt', 'w', encoding='utf-8').write(fin)
for lang, vals in TR.items():
    p = f'{T}/tr/{lang}.tsv'
    t = open(p, encoding='utf-8').read().rstrip('\n')
    t += ''.join(f'\n{186 + i}\t{v}' for i, v in enumerate(vals))
    open(p, 'w', encoding='utf-8').write(t)
    jp = f'{A}/{lang}.json'
    d = json.load(open(jp, encoding='utf-8'))
    for k, v in zip(KEYS, vals): d[k] = v
    json.dump(d, open(jp, 'w', encoding='utf-8'), ensure_ascii=False, indent=0, sort_keys=True)
print('ok', len(TR))
