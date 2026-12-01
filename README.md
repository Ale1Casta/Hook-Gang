# Hook Gang

App Android di pesca (Kotlin + Jetpack Compose) con la logica in un modulo Kotlin Multiplatform `shared`.
Il piano completo è in "App di pesca – piano di sviluppo".

## Struttura

```
catalogo/            catalogo delle specie, pubblicato su GitHub
  specie.json        le schede (oggi: menola, fragolino, mormora, tanuta)
  versione.json      solo il numero di versione: l'app lo legge per sapere se riscaricare specie.json
  img/               le foto
config/
  indice.json        pesi dell'indice di attività (mangianza), scaricati dall'app all'avvio
shared/              logica comune (KMP): catalogo, diario (Room), meteo Open-Meteo, maree,
                     sole e luna, indice di attività
androidApp/          app Android: schermate Compose, foto, GPS, mappa OpenStreetMap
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

## Regolare l'indice di attività

L'indice (0–100, ora per ora) somma una base, i periodi solunari (luna al transito e al sorgere/tramonto,
pesati con la fase), alba e tramonto e il cambio di marea; toglie punti con pressione in forte calo,
mare mosso e vento forte. Tutti i numeri sono in `config/indice.json`:

1. Cambia i valori (le durate sono in minuti, le soglie in hPa, metri e nodi).
2. Aumenta `versione`.
3. Controlla con `./gradlew :shared:jvmTest` (segnala nomi sbagliati e valori assurdi).
4. Commit e push: l'app scarica i pesi nuovi alla prossima apertura.

## Compilare e installare

Aprire la cartella in Android Studio e premere Run, oppure da terminale:

```
./gradlew :androidApp:assembleDebug
```

L'APK è in `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.

## Firma dell'APK

Gli APK di release si firmano con la chiave in `firma/` (`hookgang.jks` e `firma.properties`, con la password).
La cartella è esclusa da Git: **tienine una copia di sicurezza fuori dal PC**. Con un'altra chiave gli aggiornamenti
non si installano sopra la versione esistente (bisogna disinstallare l'app; il diario poi si recupera dal server).
Se la cartella manca, la compilazione usa la chiave di debug del computer.
