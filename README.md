# Zverolekár v okolí

Android aplikácia, ktorá nájde najbližšieho veterinára na Slovensku (Kotlin + Jetpack Compose + MapLibre). Bez prihlásenia, SK / EN.

- **Mapa**: ambulancie v okruhu 20, 50, 100 km alebo celé Slovensko, podľa GPS alebo zvoleného mesta
- **Kliniky**: všetky ambulancie, hľadanie podľa mesta, názvu a kraja bez GPS
- **Pohotovosť**: najbližšia pohotovosť a práve otvorené ambulancie
- **Profil**: zvieratká, uložené kliniky, jazyk. Všetko iba v telefóne

## Údaje
Zoznam je v `app/src/main/assets/vets.json` a pochádza z OpenStreetMap (© prispievatelia OpenStreetMap, ODbL) a Overture Maps (Overture Maps Foundation, CDLA-Permissive-2.0 / Apache-2.0); spojený zoznam je dostupný pod ODbL. Obnovuje sa pri každom zostavení a každý pondelok; aplikácia si nový zoznam stiahne sama.
Ručné opravy patria do `data/opravy.json`: `pridat` (nová ambulancia), `upravit` (oprava podľa id), `skryt` (id na skrytie). Príklad:

```json
{
  "skryt": ["n123"],
  "upravit": { "w456": { "p": "+421905123456", "h": "24/7", "e": 1 } },
  "pridat": [{ "id": "x1", "n": "Názov", "la": 48.77, "lo": 18.62, "c": "Prievidza", "a": "Ulica 1", "k": "TN", "p": "+421..." }]
}
```

## Inštalácia do telefónu
Každý push do `main` zostaví APK a dá ho do **Releases**. V telefóne stiahni `Zverolekar-N-telefon.apk` a nainštaluj.

## Google Play
So secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` vznikne aj podpísaný `.aab`.

Balík: `sk.vespal.zverolekar` · © VESPAL s. r. o.
