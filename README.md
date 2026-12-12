# Hook Gang

L'app di pesca del nostro gruppo: diario delle catture, meteo e maree con un indice di attività,
catalogo delle specie con la mappa dei posti di pesca, e classifica tra amici.

Esiste in due versioni con le stesse funzioni e gli stessi dati:

| Versione | Per chi | Dove |
|---|---|---|
| **App Android** | telefoni Android | [**Scarica l'APK**](https://github.com/Ale1Casta/Hook-Gang/raw/main/download/HookGang.apk) (`download/HookGang.apk`) |
| **Web app** | iPhone, iPad, computer (e anche Android) | **https://ale1casta.github.io/Hook-Gang/** (codice in `web/`) |

---

## Come si usa

### App Android

1. Scarica [`HookGang.apk`](https://github.com/Ale1Casta/Hook-Gang/raw/main/download/HookGang.apk) sul telefono
   (dal link qui sopra, oppure dal file che ti hanno mandato su WhatsApp o Drive).
2. Aprilo. La prima volta Android chiede di permettere l'installazione "da origini sconosciute" per l'app da cui
   lo stai aprendo (browser, WhatsApp, File): consenti e torna indietro.
3. Tocca **Installa**, poi apri Hook Gang.

**Aggiornamenti:** quando esce una versione nuova l'app mostra **"Aggiornamento disponibile"**: tocca **Aggiorna**
e la scarica e installa da sola, sopra quella vecchia, senza disinstallare (i dati restano). La prima volta Android
chiede di consentire a Hook Gang di installare app. In alternativa si può sempre riscaricare l'APK dal link qui sopra.

### Web app (iPhone, iPad, computer)

1. Apri **https://ale1casta.github.io/Hook-Gang/** in **Safari** (su Android in Chrome).
2. Tocca **Condividi → Aggiungi alla schermata Home**: diventa un'icona che si apre a schermo intero, come un'app.
3. Aprila dalla schermata Home.

**Aggiornamenti:** automatici. Se non vedi una novità, chiudi la web app e riaprila.

### Entrare nel gruppo (entrambe le versioni)

1. Vai nella sezione **Classifica** e scrivi la tua email: arriva un **codice** (se non lo trovi guarda nello spam).
2. Inserisci il codice e scegli il tuo nome (o soprannome).
3. Inserisci il **codice di invito del gruppo**: chi è già dentro lo trova in Classifica (tocca il codice per copiarlo).

Con lo stesso account puoi usare app e web app insieme: catture, foto e spot sono gli stessi. Se cambi telefono o
reinstalli l'app, rifai l'accesso e il diario torna da solo, foto comprese.

---

## Cosa fa

**Meteo** — previsione ora per ora di tempo e probabilità di pioggia, vento (da terra o dal mare), raffiche, onde,
pressione, temperatura dell'aria e dell'acqua e marea, con sole e luna. Ogni ora ha un **indice di attività** (0–100)
che stima quanto è probabile che i pesci mangino, e la giornata mostra i momenti migliori. Avvisa quando vento o mare
sono forti. Si possono guardare anche i **7 giorni passati**. Il luogo è la posizione attuale, uno spot salvato o un
punto scelto sulla mappa.

**Diario** — ogni cattura ha specie, numero, data e ora, posizione (GPS, spot o mappa), luogo, foto, misura, peso
(o la stima dalla misura), tecnica, esca, note e il meteo di quel momento allegato in automatico. Se la specie non è
nel catalogo si scrive a mano, oppure si sceglie **"Non so la specie"** con una foto. Inoltre:
- **"Sono a pesca"**: si apre un'uscita (luogo, tecnica, esca) e le catture fatte nel frattempo finiscono nel suo
  riquadro; alla fine compare un riassunto. Si possono registrare anche le **uscite senza catture**.
- **Ricerca** (specie, posto, esca, note) e **filtri** per specie, tecnica ed esca, con un calendario delle uscite.
- Tre viste: **Catture** per giorno, **Per specie** con i record personali di ognuna, **Condizioni** (quanti pesci
  per uscita con ogni mare, vento, luna e ora del giorno, uscite a vuoto comprese).
- Un **pallino rosso** sulle proprie catture che hanno commenti o reazioni nuove.
- Toccando la **foto** di una cattura (anche di quelle del gruppo) si apre a tutto schermo, intera: si
  **ingrandisce** con due dita o con un doppio tocco e si sposta col dito (sul computer anche con la rotellina).
- **Esportazione in CSV** per Excel o Fogli Google.

**Catalogo** — due sezioni:
- **Specie**: le schede dei pesci (riconoscimento, specie simili cliccabili, misura minima di legge, specie protette
  e avvisi, periodo, peso tipico, tecniche, esche, cucina), con le proprie catture e in fondo le foto del gruppo.
  Filtri rapidi da una tendina sotto la ricerca: di stagione, già presa, mai presa, con misura minima, per tecnica.
- **Mappa**: i posti di pesca del gruppo. Verde: posizioni condivise con catture; grigio: senza catture;
  azzurro: le proprie catture con posizione privata; arancio: i propri spot. Le catture vicine a uno spot finiscono
  nel suo segnaposto. Il bottone in basso a destra filtra per tipo, "solo le mie" e periodo; tenendo premuto sulla
  mappa si salva uno spot.

**Classifica** — tre sezioni, per mese, anno o sempre, anche nei periodi passati (frecce ‹ ›):
- **Classifica**: il podio, le posizioni guadagnate o perse e il pesce più grande del periodo.
- **Catture**: la bacheca delle catture del gruppo, con **reazioni** (emoji) e **commenti**.
- **Numeri**: le statistiche del gruppo.

Si può condividere un **riepilogo** del periodo come immagine in formato storia. Toccando un nome si apre il profilo
con statistiche e calendario delle uscite.

**Novità** — un **pallino rosso** segnala i commenti nuovi degli altri e le reazioni nuove alle proprie catture: sulle
schede Classifica e Diario, sulla cattura e, in Classifica › Catture, sulle frecce verso il periodo in cui si trova. Se
la novità è in un altro mese, una riga **"Vai"** porta direttamente a quella cattura. Un **pallino blu** segnala invece
le **catture nuove** degli altri del gruppo, negli stessi posti (dove ci sono entrambi vince il rosso); si spegne quando
la cattura compare in Catture o la si apre. Ad app aperta le novità si controllano ogni 30 secondi, senza dover
ricaricare. Le catture già viste e aperte sono le stesse su app e web app: aprire una cattura sul telefono spegne il
pallino anche sul computer, e viceversa (`supabase/letture.sql`).

App e web app tengono sul telefono una **copia delle catture del gruppo**, di reazioni e commenti: all'apertura si
vedono subito e dal server arriva solo quello che è cambiato (o è stato cancellato) dall'ultima volta. Le foto delle
catture si scaricano solo quando si vedono.

### Privacy

- Sul server c'è tutto il diario, come copia di sicurezza, ma **gli altri vedono solo quello che condividi**:
  specie, numero, misura, data, tecnica ed esca sempre; posizione e meteo solo con **"Condividi posizione"**;
  la foto solo con **"Condividi foto"**. **Luogo e note restano sempre privati**, e gli spot e le uscite di
  "Sono a pesca" li vedi solo tu. Reazioni e commenti li vede tutto il gruppo.
- Il server lo garantisce da solo (regole del database), non solo l'app.
- L'amministratore del progetto Supabase, dal pannello di controllo, può tecnicamente vedere tutti i dati.

---

## Per chi sviluppa

### Struttura

```
androidApp/          app Android (Kotlin, Jetpack Compose): schermate, foto, GPS, mappa OpenStreetMap
shared/              logica comune (Kotlin Multiplatform): catalogo, diario (Room), meteo Open-Meteo, maree,
                     sole e luna, indice di attività, gruppo e copia di sicurezza (Supabase), mappa del catalogo
web/                 web app (Preact + Vite + Leaflet), stesse schermate dell'app Android, pubblicata su GitHub Pages
catalogo/            catalogo delle specie, letto da app e web app direttamente da GitHub
  specie.json        le schede
  versione.json      solo il numero di versione: si riscarica specie.json solo se cambia
  img/               le foto delle specie
  CREDITI.md         autori e licenze delle foto prese da fuori
config/
  indice.json        pesi dell'indice di attività, scaricati all'avvio
supabase/            script SQL del database e configurazione delle email (CONFIGURAZIONE.md)
download/            HookGang.apk, l'ultima versione dell'app Android firmata (con una copia HookGang-<versionCode>.apk per l'avviso di aggiornamento)
firma/               chiave di firma dell'APK (esclusa da Git)
```

### Server (Supabase)

Il database, l'accesso con codice via email, le foto e le regole di privacy sono su Supabase (piano gratuito).
Per un progetto nuovo:

1. Supabase → SQL Editor → esegui `supabase/schema.sql` (crea tutto: tabelle, regole, vista delle catture del gruppo,
   classifica, spot, archivi delle foto).
2. Esegui `supabase/curatore_catalogo.sql`, mettendo nell'ultima istruzione l'email di chi cura il catalogo.
3. Configura le email del codice seguendo `supabase/CONFIGURAZIONE.md`.

Gli altri script (`peso.sql`, `commenti.sql`, `uscite.sql`, `reazioni_nuove.sql`, `novita.sql`, `letture.sql`, …) aggiornano un database già
esistente e sono già compresi in `schema.sql`; `CONFIGURAZIONE.md` dice qual è l'ultimo da eseguire. L'azione `.github/workflows/supabase-sveglia.yml` tiene sveglio il
progetto gratuito, che altrimenti va in pausa dopo una settimana senza uso.

### Catalogo delle specie

App e web app leggono `catalogo/` da `raw.githubusercontent.com`: **il repository deve restare pubblico**.
All'avvio mostrano la copia salvata (o quella inclusa nell'APK) e scaricano `specie.json` solo se `versione.json`
è cambiato.

Le specie nuove arrivano dalle catture: nel Catalogo, chi cura il catalogo vede **"N specie da schedare"** (nomi
scritti a mano e "Non so la specie" di tutto il gruppo) e con **"Scarica per il catalogo"** ottiene uno ZIP con
l'elenco e le foto. La procedura completa (riconoscimento, foto, campi, stile) è in
[`catalogo/GUIDA_NUOVE_SPECIE.md`](catalogo/GUIDA_NUOVE_SPECIE.md); in breve:

1. Aggiungi le schede in `catalogo/specie.json`, con la foto in `catalogo/img/` (quella della cattura; se manca, una
   foto con licenza libera citata in `catalogo/CREDITI.md`).
2. In ogni scheda nuova metti `alias` (altri nomi con cui la si scrive) e `catture` (gli identificativi delle catture
   riconosciute dalla foto): app e web app collegano da sole quelle catture alla scheda.
3. Aumenta `versione` **sia** in `specie.json` **sia** in `versione.json`.
4. Controlla con `./gradlew :shared:jvmTest` (JSON valido, id unici, foto presenti, versioni coerenti).
5. Commit e push: alla prossima apertura tutti vedono il catalogo nuovo.

### Indice di attività

L'indice (0–100, ora per ora) parte dal valore del giorno, che viene dalla fase lunare come nelle tabelle solunari
(alto vicino a luna nuova e piena, basso ai quarti) con un piccolo aggiustamento per l'ampiezza della marea. Le ore
ne prendono una parte: le ore morte circa il 40%, quelle con luna al transito o al sorgere/tramonto, alba o tramonto
e cambio di marea fino al valore pieno (i periodi si combinano senza superarlo). Pressione in forte calo, mare mosso
e vento forte tolgono punti. Tutti i numeri sono in `config/indice.json`: cambia i valori, aumenta `versione`,
controlla con `./gradlew :shared:jvmTest`, commit e push.

### Compilare

App Android (serve il JDK di Android Studio):

```
./gradlew :shared:jvmTest              # test della logica comune
./gradlew :androidApp:assembleRelease  # APK firmato: androidApp/build/outputs/apk/release/
```

Per pubblicare una versione nuova: aumenta `versionCode` e `versionName` in `androidApp/build.gradle.kts`,
poi `./gradlew :androidApp:lintRelease :androidApp:pubblicaApk` (copia l'APK in `download/` come `HookGang.apk` e
`HookGang-<versionCode>.apk`, toglie la copia della versione precedente e aggiorna `download/versione-app.json`, che fa
comparire l'avviso di aggiornamento nelle app installate), poi commit e push.

Web app:

```
cd web
npm ci
npm run dev      # anteprima su http://localhost:5173/Hook-Gang/ (con ?prova un utente finto)
npm run build
```

Ogni push che tocca `web/` la pubblica da solo su GitHub Pages (`.github/workflows/pwa.yml`).

### Firma dell'APK

Gli APK di release si firmano con la chiave in `firma/` (`hookgang.jks` e `firma.properties`, con la password).
La cartella è esclusa da Git: **tienine una copia di sicurezza fuori dal PC**. Con un'altra chiave gli aggiornamenti
non si installano sopra la versione esistente (bisogna disinstallare l'app; il diario poi si recupera dal server).
Se la cartella manca, la compilazione usa la chiave di debug del computer.
