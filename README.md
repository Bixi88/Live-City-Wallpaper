# City Weather Live Wallpaper

Live wallpaper Android: skyline animata che segue ora e meteo reali di una città
(dati Open-Meteo, gratis e senza chiave). Tutte le funzioni sono sbloccate.

## Città

- **Dubai** — grattacieli, neon, ruota panoramica e ferrovia sopraelevata.
- **Salerno** — lungomare, mare, molo, Castello di Arechi, Duomo e Luci d'Artista.
- **Tokyo** — Fuji, skyline neon, Tokyo Tower, Skytree, vicoli con
  lanterne e distributori, treno sopraelevato e Senso-ji. Il giro è lungo
  44 larghezze di schermo, in coordinate del mondo come Salerno: Shinjuku,
  Akihabara, quartiere vecchio, costa con magazzini e gru, mare aperto con
  Rainbow Bridge, isola, vulcano, galeone, castello e faro illuminati,
  costa di rientro e di nuovo città. Nel mare non c'è nessun grattacielo,
  in nessun livello. Sulla strada resta solo l'auto scelta, senza taxi o
  bus. Di sera le insegne neon si accendono e, con l'asfalto bagnato, si
  riflettono in verticale. In stagione compaiono sakura, hanabi estivi,
  lanterne di Capodanno, illuminazioni invernali e foglie rosse autunnali.

## Meteo

In modalità live lo sfondo segue alba, tramonto e condizioni reali del luogo
scelto o della posizione del telefono. Le condizioni riconosciute sono:
sereno, nuvoloso, **nebbia**, **pioviggine**, pioggia, **temporale**,
**grandine** e neve.

Il **vento reale** (velocità, direzione di provenienza e raffiche da
Open-Meteo) inclina pioggia, pioviggine, grandine e neve, fa derivare nuvole
e banchi di nebbia, piega le palme e solleva le onde del mare di Salerno,
con schiuma quando il vento è forte. In modalità manuale velocità e
direzione del vento si impostano con due slider nella scheda "Cielo".

L'asfalto ha memoria: si bagna durante le precipitazioni, resta bagnato con
pozzanghere e riflessi dopo che smette di piovere e si asciuga gradualmente,
più in fretta con sole e vento, più lentamente di notte o con la nebbia.

## Cielo ed eventi stagionali

- **Fase lunare reale** del giorno: falce, quarti, gibbosa e luna piena.
- **Stelle cadenti** occasionali nelle notti limpide, più frequenti durante
  gli sciami meteorici (Perseidi, Geminidi, Quadrantidi, Liridi, Orionidi).
- **Ricorrenze automatiche**: fuochi d'artificio a Capodanno (dalle 23:54
  circa alle 00:20), Ferragosto, Natale, Halloween (con Luna arancione e
  pipistrelli) e San Valentino; scintillii dorati la vigilia e il giorno di
  Natale. In modalità manuale, il giorno della ricorrenza l'evento si può
  provare in anteprima impostando a mano un'ora nella sua finestra.

## Struttura del codice

Il renderer principale tiene lo stato del frame e orchestra la scena; il
resto è diviso in moduli con responsabilità precise:

- `app/cityweather/SceneRenderer.kt` — cielo, strada, lampioni, auto,
  pozzanghere ed eventi stagionali.
- `app/cityweather/city/` — temi città (`CityTheme`, registro `CityThemes`)
  e disegno specifico di Dubai (`DubaiScene`), Salerno (`SalernoScene`) e
  Tokyo (`TokyoScene`, con calendario stagionale in `TokyoEvents` e giro
  città/mare in coordinate del mondo in `TokyoPhases`).
- `app/cityweather/weather/` — condizioni meteo, vento, traduzione dei
  codici WMO (`WeatherMapping`) e scaricamento da Open-Meteo (`WeatherRepo`).
- `app/cityweather/effects/` — precipitazioni e nebbia, fase e disegno della
  Luna, stelle cadenti, eventi stagionali e strada bagnata (`WetRoadState`).

La logica pura (mappatura meteo, vento, Luna, calendario degli eventi,
asciugatura della strada) è coperta da test in `app/src/test/`.

## Build

Il workflow GitHub Actions compila l'APK debug a ogni push su `main` e lo
pubblica come release; l'app si aggiorna da sola da quelle release.
