"""Letoltes szakaszai (2026-12-16): uj kulcsok 180-185 a final.txt-be es a tr/<lang>.tsv-kbe."""
import os
T = os.path.dirname(os.path.abspath(__file__))
KEYS = ['MP3 ÁTALAKÍTÁS ·', 'MP4 ÖSSZEFŰZÉS ·', 'Átalakítás MP3-ra: {0}%', 'Összefűzés: {0}% · {1}', 'Átalakítás MP3-ra', 'Összefűzés']
TR = {
 'en': ['MP3 CONVERSION ·', 'MP4 MERGING ·', 'Converting to MP3: {0}%', 'Merging: {0}% · {1}', 'Converting to MP3', 'Merging'],
 'de': ['MP3-UMWANDLUNG ·', 'MP4-ZUSAMMENFÜHRUNG ·', 'Umwandlung in MP3: {0}%', 'Zusammenführen: {0}% · {1}', 'Umwandlung in MP3', 'Zusammenführen'],
 'fr': ['CONVERSION MP3 ·', 'ASSEMBLAGE MP4 ·', 'Conversion en MP3 : {0} %', 'Assemblage : {0} % · {1}', 'Conversion en MP3', 'Assemblage'],
 'es': ['CONVERSIÓN A MP3 ·', 'UNIÓN MP4 ·', 'Convirtiendo a MP3: {0}%', 'Uniendo: {0}% · {1}', 'Convirtiendo a MP3', 'Uniendo'],
 'it': ['CONVERSIONE MP3 ·', 'UNIONE MP4 ·', 'Conversione in MP3: {0}%', 'Unione: {0}% · {1}', 'Conversione in MP3', 'Unione'],
 'pt': ['CONVERSÃO PARA MP3 ·', 'JUNÇÃO MP4 ·', 'A converter para MP3: {0}%', 'A juntar: {0}% · {1}', 'A converter para MP3', 'A juntar'],
 'nl': ['MP3-CONVERSIE ·', 'MP4 SAMENVOEGEN ·', 'Omzetten naar MP3: {0}%', 'Samenvoegen: {0}% · {1}', 'Omzetten naar MP3', 'Samenvoegen'],
 'pl': ['KONWERSJA MP3 ·', 'ŁĄCZENIE MP4 ·', 'Konwersja do MP3: {0}%', 'Łączenie: {0}% · {1}', 'Konwersja do MP3', 'Łączenie'],
 'cs': ['PŘEVOD NA MP3 ·', 'SPOJOVÁNÍ MP4 ·', 'Převod na MP3: {0} %', 'Spojování: {0} % · {1}', 'Převod na MP3', 'Spojování'],
 'hr': ['PRETVORBA U MP3 ·', 'SPAJANJE MP4 ·', 'Pretvorba u MP3: {0} %', 'Spajanje: {0} % · {1}', 'Pretvorba u MP3', 'Spajanje'],
 'sl': ['PRETVORBA V MP3 ·', 'ZDRUŽEVANJE MP4 ·', 'Pretvorba v MP3: {0} %', 'Združevanje: {0} % · {1}', 'Pretvorba v MP3', 'Združevanje'],
 'sr': ['КОНВЕРЗИЈА У MP3 ·', 'СПАЈАЊЕ MP4 ·', 'Конверзија у MP3: {0}%', 'Спајање: {0}% · {1}', 'Конверзија у MP3', 'Спајање'],
 'bg': ['КОНВЕРТИРАНЕ В MP3 ·', 'ОБЕДИНЯВАНЕ MP4 ·', 'Конвертиране в MP3: {0}%', 'Обединяване: {0}% · {1}', 'Конвертиране в MP3', 'Обединяване'],
 'ru': ['КОНВЕРТАЦИЯ В MP3 ·', 'СКЛЕЙКА MP4 ·', 'Конвертация в MP3: {0}%', 'Склейка: {0}% · {1}', 'Конвертация в MP3', 'Склейка'],
 'el': ['ΜΕΤΑΤΡΟΠΗ ΣΕ MP3 ·', 'ΣΥΝΕΝΩΣΗ MP4 ·', 'Μετατροπή σε MP3: {0}%', 'Συνένωση: {0}% · {1}', 'Μετατροπή σε MP3', 'Συνένωση'],
 'tr': ['MP3 DÖNÜŞTÜRME ·', 'MP4 BİRLEŞTİRME ·', "MP3'e dönüştürülüyor: %{0}", 'Birleştiriliyor: %{0} · {1}', "MP3'e dönüştürülüyor", 'Birleştiriliyor'],
 'sv': ['MP3-KONVERTERING ·', 'MP4-SAMMANFOGNING ·', 'Konverterar till MP3: {0} %', 'Fogar samman: {0} % · {1}', 'Konverterar till MP3', 'Fogar samman'],
 'no': ['MP3-KONVERTERING ·', 'MP4-SAMMENSLÅING ·', 'Konverterer til MP3: {0} %', 'Slår sammen: {0} % · {1}', 'Konverterer til MP3', 'Slår sammen'],
 'da': ['MP3-KONVERTERING ·', 'MP4-SAMMENFLETNING ·', 'Konverterer til MP3: {0} %', 'Fletter: {0} % · {1}', 'Konverterer til MP3', 'Fletter'],
 'fi': ['MP3-MUUNNOS ·', 'MP4-YHDISTÄMINEN ·', 'Muunnetaan MP3:ksi: {0} %', 'Yhdistetään: {0} % · {1}', 'Muunnetaan MP3:ksi', 'Yhdistetään'],
 'et': ['MP3-TEISENDUS ·', 'MP4 ÜHENDAMINE ·', 'Teisendamine MP3-ks: {0}%', 'Ühendamine: {0}% · {1}', 'Teisendamine MP3-ks', 'Ühendamine'],
 'lv': ['MP3 PĀRVEIDOŠANA ·', 'MP4 APVIENOŠANA ·', 'Pārveido uz MP3: {0}%', 'Apvieno: {0}% · {1}', 'Pārveido uz MP3', 'Apvieno'],
 'lt': ['KONVERTAVIMAS Į MP3 ·', 'MP4 SUJUNGIMAS ·', 'Konvertuojama į MP3: {0} %', 'Sujungiama: {0} % · {1}', 'Konvertuojama į MP3', 'Sujungiama'],
}
fin = open(f'{T}/final.txt', encoding='utf-8').read().rstrip('\n')
assert 'Összefűzés' not in fin
fin += ''.join(f'\n{180 + i}\t{k}' for i, k in enumerate(KEYS))
open(f'{T}/final.txt', 'w', encoding='utf-8').write(fin)
for lang, vals in TR.items():
    p = f'{T}/tr/{lang}.tsv'
    t = open(p, encoding='utf-8').read().rstrip('\n')
    t += ''.join(f'\n{180 + i}\t{v}' for i, v in enumerate(vals))
    open(p, 'w', encoding='utf-8').write(t)
print('ok', len(TR))
