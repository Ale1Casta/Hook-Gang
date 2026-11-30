# Hook Gang

App Android di pesca (Kotlin + Jetpack Compose) con la logica in un modulo Kotlin Multiplatform `shared`.
Il piano completo è in "App di pesca – piano di sviluppo".

## Struttura

```
catalogo/            catalogo delle specie, pubblicato su GitHub
  specie.json        le schede (oggi: menola, fragolino, mormora, tanuta)
  versione.json      solo il numero di versione: l'app lo legge per sapere se riscaricare specie.json
  img/               le foto
shared/              logica comune (KMP): modello Specie, ricerca, download con versione e cache
androidApp/          app Android: navigazione a quattro schede e schermate Compose
```

## Come funziona il catalogo

1. All'avvio l'app mostra subito la copia locale: quella scaricata l'ultima volta oppure, al primo avvio,
   quella inclusa nell'APK (la cartella `catalogo/` viene copiata negli asset in fase di build).
2. Poi scarica `catalogo/versione.json` da GitHub. Solo se il numero è più alto della copia locale
   scarica `specie.json` e lo salva in cache. Senza rete resta tutto com'è.
3. Le foto si caricano da GitHub e restano nella cache delle immagini; se non c'è rete si usa la copia nell'APK.

Il repository GitHub è impostato in `gradle.properties` (`catalogo.repo` e `catalogo.branch`).
Finché il repository non esiste o è privato, la riga di stato nel Catalogo dice "offline" e l'app usa la copia inclusa.
**Il repository deve essere pubblico**, perché l'app legge i file da `raw.githubusercontent.com` senza login.

## Aggiungere o modificare una specie

1. Modifica `catalogo/specie.json` (ed eventualmente aggiungi la foto in `catalogo/img/`).
2. Aumenta `versione` **sia** in `specie.json` **sia** in `versione.json`.
3. Controlla il file: `./gradlew :shared:jvmTest` (verifica JSON, id duplicati, foto mancanti, versioni coerenti).
4. Commit e push: alla prossima apertura l'app di tutti scarica il catalogo nuovo.

## Compilare e installare

Aprire la cartella in Android Studio e premere Run, oppure da terminale:

```
./gradlew :androidApp:assembleDebug
```

L'APK è in `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.
