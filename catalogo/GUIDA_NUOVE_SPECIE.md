# Guida: inserire nuove specie nel catalogo

Procedura da seguire ogni volta che arriva lo ZIP **"Scarica per il catalogo"**
(`hook-gang-da-schedare-AAAA-MM-GG.zip`), scaricato dalla sezione Catalogo → "N specie da schedare"
da chi cura il catalogo. Serve a chi aggiorna il catalogo (Claude incluso) per lavorare sempre allo stesso modo.

---

## 0. Il lavoro in breve

Una specie nuova nasce già **piena**: tutte e quattro le parti della scheda, le ricette e il badge. Per ognuna, nell'ordine:

- [ ] riconoscerla e cercare le altre varietà: scheda sola, variante o gruppo nuovo (punto 2)
- [ ] la foto e, se viene da fuori, la riga in `catalogo/CREDITI.md` (punto 3)
- [ ] la scheda in `catalogo/specie.json`, sezione `specie` (punto 4); per un gruppo nuovo, anche quella del gruppo
- [ ] le schede che c'erano già: aggiungerla ai `parenti` delle specie vicine e toglierla dall'elenco `fuori` del test, se c'era
- [ ] la sezione `cucina`: il suo `id` in **un** tipo e nelle ricette adatte, più un piatto suo
- [ ] la sezione `pesca`, solo se usa un'esca o una tecnica che non c'è ancora
- [ ] il codice, solo nei casi di [Quando serve anche un'app nuova](#quando-serve-anche-unapp-nuova)
- [ ] il badge a livelli, con l'anteprima all'utente (punto 5)
- [ ] versione, test, uno sguardo alla scheda nella web app, pubblicazione (punto 7) e che cosa dire (punto 8)

**Dove finisce ogni campo**, nell'ordine in cui si legge:

| Parte | Riquadri | Campi |
|---|---|---|
| In cima | nome, foto, Minima / Taglia / Stagione, avvisi | `nome`, `scientifico`, `alias`, `foto`, `misuraMinimaCm`, `tagliaComuneCm`, `mesiMigliori`, `protetta`, `regole`, `attenzione` |
| Pesca | Quando esce; la lenza disegnata; Come si fa; le esche; Con la stessa lenza | `mesiMigliori`, `periodo`, `quandoEsce`, `temperatura`; `tecniche`, `lenze`; `passi`; `esche` |
| Riconoscerla | descrizione; I segni da guardare; Confrontala con; Da non confondere con; Non farti ingannare; varianti | `descrizione`; `segni`; `confronti`; `confusione`; `inganni`; `gruppo`, `segno` |
| Cucina | che carne è; le ricette; quanta ne serve e che cosa fare appena presa; avviso | `cucina`; `cucina.ricette`; `cucina.tipi`; `avvisoCucina` |
| Biologia | Il suo anno; Dove vive; Lo sapevi?; Quanto pesa; Come cresce; Come vive; Cosa mangia; I parenti | `mesiRiva`, `mesiRiproduzione`, `riproduzione`; `profondita`, `habitat`; `curiosita`; `pesoLunghezza`, `tagliaMaxCm`; `crescita`; `comeVive`; `dieta`; `parenti` |

Gli altri campi: `riconoscimento`, `montatura`, `consigli` e `consigliDetti` servono alle app vecchie; `acqua` e `minimaRegionale` decidono in quali elenchi
sta la scheda e che cosa dice "Minima"; `credito` va nella schermata Crediti; `alias` e `catture` collegano le catture già registrate.

**Schede da prendere come modello**: `dentex-dentex` (di mare, variante), `esox-lucius` (d'acqua dolce), `octopus-vulgaris` (non è un pesce),
`diplodus` (gruppo), `acipenser-naccarii` (protetta). Per i nomi ammessi di tecniche (con le voci della lenza), esche e icone:

```
python -X utf8 -I -c "import json; c=json.load(open('catalogo/specie.json',encoding='utf8')); p=c['pesca']; print(*[t['nome']+': '+', '.join(t['voci']) for t in p['tecniche']],sep='\n'); print('Esche:',', '.join(e['nome'] for e in p['esche'])); print('Icone:',', '.join(sorted({x['icona'] for s in c['specie'] for x in s['curiosita']})))"
```

## 1. Aprire lo ZIP

Estrarre in una cartella nuova e vuota, **fuori dal repository** (per esempio nella cartella temporanea):

```
python -I -c "import zipfile,sys; z=zipfile.ZipFile(sys.argv[1]); z.extractall(sys.argv[2]); print(open(sys.argv[2]+'/specie-da-schedare.txt',encoding='utf-8').read())" ZIP CARTELLA
```

Dentro ci sono:
- `specie-da-schedare.txt`: una voce per specie, con
  - il **nome scritto a mano** (fra virgolette) oppure **"Specie sconosciuta (da riconoscere dalla foto)"**;
  - quante catture e l'ultima data;
  - `catture:` gli **identificativi (uuid)** delle catture → servono al punto 4;
  - `foto:` i nomi dei file allegati (`1-1.jpg`, `2-1.jpg`…) oppure `nessuna` (con il nome scritto a mano è solo consigliata).
  Servono **solo a riconoscere il pesce**, mai per la scheda (punto 3).
- le foto numerate: `N-M.jpg` = voce N, foto M.

Le voci con lo stesso nome (anche scritto con maiuscole o spazi diversi) sono già unite in una sola.
Ogni "Specie sconosciuta" è una voce a sé: ognuna è un pesce diverso.

## 2. Riconoscere la specie

- **Con foto**: riconoscerla dalla foto (forma del corpo, macchie, bande, pinne, bocca). Indicare all'utente
  i segni su cui ci si è basati.
- **Solo nome**: usare il nome. Se il nome è **generico** (es. "bavosa", "sarago", "ghiozzo") scegliere la
  specie **più comune per chi pesca da riva in Alto Adriatico / golfo di Trieste**, e dirlo all'utente chiedendo
  conferma o una foto ("bavosa" → *Parablennius gattorugine*). Se per quel nome c'è già un **gruppo** (es. "cefalo"
  → `mugilidae`) le catture vanno nelle `catture` della scheda del gruppo, cioè "non so quale".
- **Dubbi** (foto poco chiara, due specie possibili): non inventare. Dire quali sono le candidate e chiedere
  un'altra foto o un dettaglio prima di scrivere la scheda.
- **Specie già nel catalogo** con un nome diverso (es. "fragolino" scritto a mano quando la scheda è "Pagello
  fragolino"): non creare una scheda nuova, aggiungere il nome agli `alias` della scheda esistente e gli uuid alle sue
  `catture`.

### Famiglia e varietà: sempre, per ogni specie nuova

**Prima di scrivere una scheda** (anche quando l'utente chiede solo "aggiungi il barracuda") si controlla se nei mari
o nei fiumi e laghi italiani ci sono altre specie che chi pesca chiama con lo stesso nome o che stanno nella stessa famiglia e si confondono:

1. **Cercarle**: le altre specie del genere e della famiglia presenti in Italia (FishBase, liste delle specie italiane), e
   quelle con lo stesso nome comune ("barracuda" → comune e boccagialla; "razza" → chiodata, stellata, quattrocchi;
   "leccia" → amia e stella).
2. **Controllare che in Italia ci siano davvero**: quante osservazioni verificate ci sono su iNaturalist
   (`https://api.inaturalist.org/v1/observations?taxon_name=NOME%20SCIENTIFICO&quality_grade=research&place_id=6973&per_page=0`,
   campo `total_results`; 6973 è l'Italia). Zero osservazioni e nessuna notizia di catture: non si aggiunge e non si cita
   (è successo con la "lampuga minore" e la palamita bianca), dicendolo all'utente.
3. **Se ce n'è almeno un'altra, si fa subito il gruppo** (punto 4, "Gruppi di specie simili") con **tutte** le varietà,
   ognuna con la sua scheda e la sua foto: mai una varietà sola con le altre soltanto nominate.
4. **Se è l'unica**, si scrive la scheda da sola e lo si dice all'utente.
5. Se la specie c'era già da sola e ne arriva una sorella, quella che c'era diventa una variante: il nome si precisa
   ("Barracuda" → "Barracuda comune"), il nome generico passa agli `alias` del gruppo, e **badge per specie e titolo si
   spostano sull'id del gruppo** (`PER_SPECIE` e `TITOLI`, punti 5 e 6).

### Specie citate in "Da non confondere con"

Ogni specie nominata in `confusione` si apre con un tocco, se è nel catalogo. Quindi:
- scrivere il nome **come nella scheda** (o come in uno dei suoi `alias`): `"Totano: ..."`, `"Aguglia: ..."`;
- se la specie citata **non c'è**, proporre all'utente di aggiungerla. Finché non c'è, va scritta nell'elenco `fuori` del
  test `leSpecieCitateSiAprono` (`FileCatalogoTest.kt`): così non si dimentica, e il test avvisa se un collegamento si rompe;
- quando si aggiunge una specie, guardare in quell'elenco: se c'era, toglierla.

## 3. La foto della scheda

1. **Mai la foto di chi ha preso il pesce** (deciso dall'utente il 1 gennaio 2027): quella della voce serve solo a
   riconoscerlo. Lo promettono anche i termini d'uso. Unica eccezione, mai di propria iniziativa: se l'utente vuole una foto
   molto bella, prima la chiede a chi l'ha scattata; con il suo sì scritto va in `CREDITI.md` con il nome che vuole lui.
2. **Si cerca sempre online** una foto con licenza libera: pesce intero, visto di lato, ben riconoscibile.
   L'app va sugli store con pubblicità e abbonamenti: **solo licenze che permettono l'uso commerciale**
   (CC0, CC BY, CC BY-SA, pubblico dominio). **Mai CC BY-NC o CC BY-ND**. Se non c'è una foto, va bene una
   tavola antica in pubblico dominio (Bloch, Merculiano, Cunningham…).
   Per tutte e due le fonti: User-Agent generico (per esempio `CatalogoPesci/1.0`), anteprime scaricate in una
   cartella nuova, guardarle e sceglierne una.

   **Prima scelta: Wikimedia Commons** (licenze CC0, CC BY, CC BY-SA).
   - Ricerca: `https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=NOME%20SCIENTIFICO&gsrnamespace=6&prop=imageinfo&iiprop=url|extmetadata|size&iiurlwidth=500&format=json`
   - Commons limita chi scarica tanto: anteprime nelle misure standard (500, 960, 1280 px di larghezza),
     qualche secondo fra un file e l'altro; il nome scientifico può essere cambiato (provare anche il vecchio,
     es. *Liza ramada* per *Chelon ramada*).
   - Autore e licenza sono in `extmetadata` (`Artist`, `LicenseShortName`); la pagina della foto è `descriptionurl`.

   **Seconda scelta: iNaturalist**, se su Commons non c'è una foto decente (molte foto di pescatori e subacquei,
   con la specie verificata dalla comunità). Solo licenze CC0, CC BY, CC BY-SA.
   - Trovare la specie: `https://api.inaturalist.org/v1/taxa?q=NOME%20SCIENTIFICO&rank=species&per_page=1` → `results[0].id`
   - Foto con licenza libera, osservazioni verificate:
     `https://api.inaturalist.org/v1/observations?taxon_id=ID&quality_grade=research&photo_license=cc0,cc-by,cc-by-sa&photos=true&order_by=votes&per_page=20`
   - Per ogni osservazione: `photos[].url` (sostituire `square` con `large` per la foto grande), `photos[].license_code`,
     `photos[].attribution` (autore e licenza già scritti), `uri` (pagina dell'osservazione).
   - Scartare foto di pesci in mano con lo sfondo confuso o parziali, se ce ne sono di migliori.

   Poi, per la foto scelta (da qualunque fonte):
   - aggiungere una riga a `catalogo/CREDITI.md`: file, autore, licenza, link alla pagina della foto;
   - scrivere gli stessi dati nel campo `credito` della scheda (e in quella del gruppo, se usa la stessa foto): l'app li
     mostra nella schermata Crediti, dalle Impostazioni, **non** sotto la foto. I test controllano che coincidano.
3. **Una foto per scheda, un pesce per foto.** Se la foto mostra più pesci (foto di gruppo), ritagliare solo quello
   della scheda. Se il pesce è in verticale, ruotarlo in orizzontale e **guardare il risultato**: dorso e pinna
   dorsale in alto, pancia in basso (la testa può stare a destra o a sinistra). Mai pubblicare una foto senza averla
   guardata dopo la rotazione.
4. Ridimensionare a **lato lungo 980 px**, JPEG qualità ~82, e salvare in `catalogo/img/NOME.jpg`
   (nome in minuscolo con trattini, es. `orata.jpg`, `bavosa-gattorugine.jpg`).
   **Per sostituire una foto già pubblicata usare un nome nuovo** (es. `salpa-2.jpg`) e aggiornare `foto` nella scheda:
   app e web app tengono in memoria le immagini per indirizzo e con lo stesso nome mostrerebbero ancora quella vecchia.

```
python -c "from PIL import Image; im=Image.open('SORGENTE').convert('RGB'); im.thumbnail((980,980)); im.save('catalogo/img/NOME.jpg', quality=82, optimize=True)"
```

## 4. La scheda in `catalogo/specie.json`

Aggiungere la scheda **in fondo** all'elenco `specie`, con l'**ordine dei campi** qui sotto e lo stesso stile delle
altre (liste brevi su una riga, liste di frasi una per riga, indentazione di 2 spazi, UTF-8, accenti veri).

| Campo | Cosa contiene | Esempio |
|---|---|---|
| `id` | nome scientifico in minuscolo con il trattino | `"sparus-aurata"` |
| `nome` | nome italiano comune, con la maiuscola | `"Orata"` |
| `scientifico` | nome scientifico (genere maiuscolo) | `"Sparus aurata"` |
| `gruppo` | solo per le **varianti** di un gruppo: l'`id` della scheda del gruppo | `"mugilidae"` |
| `segno` | solo per le varianti: il segno che la distingue dalle altre, in una frase breve minuscola | `"grande macchia dorata sulla guancia"` |
| `foto` | percorso relativo a `catalogo/` (se c'è) | `"img/orata.jpg"` |
| `credito` | solo per le foto prese da fuori: autore, licenza e pagina della foto, come in `CREDITI.md` (`Public domain` si scrive `Pubblico dominio`) | `{"autore": "Diego Delso", "licenza": "CC BY-SA 4.0", "fonte": "https://…"}` |
| `descrizione` | 1–2 frasi: che pesce è, perché interessa a chi pesca | |
| `riconoscimento` | 3–4 segni per riconoscerla, il più distintivo per primo. È per le app vecchie: quelle nuove mostrano `segni` | |
| `confusione` | specie simili: `"Nome: come si distingue"`, con il nome scritto come nella sua scheda (punto 2) | `"Aguglia: muso a becco…"` |
| `segni` | i segni da guardare, da 3 a 6, **numerati sulla foto** (vedi "Schede piene") | `{"titolo": "Fascia dorata tra gli occhi", "nota": "Sbiadisce dopo la morte", "punto": [0.115, 0.3]}` |
| `confronti` | specie simili fianco a fianco: 2–4 righe `[che cosa, questa, l'altra]` | `{"specie": "oblada-melanura", "righe": [["Coda", "senza macchia", "macchia nera bordata di bianco"]]}` |
| `inganni` | quando i segni ingannano (da piccola, in amore, da grande, fuori dall'acqua) | `{"titolo": "Da piccola", "nota": "La fascia si vede poco"}` |
| `tagliaComuneCm` | `[min, max]` della taglia che si prende di solito | `[25, 40]` |
| `tagliaMaxCm` | taglia massima indicativa | `70` |
| `pesoLunghezza` | coefficienti lunghezza-peso di **FishBase** (vedi sotto) | `{"a": 0.01202, "b": 3.02}` |
| `misuraMinimaCm` | **misura minima di legge** in cm, `null` se non c'è | `20` |
| `protetta` | `true` solo se la specie è **protetta** (non si può tenere); altrimenti ometterlo | `true` |
| `minimaRegionale` | `true` solo per le specie `"tutte"` che si prendono quasi solo nei fiumi (cheppia): in "Minima" l'app scrive "Regionale" invece di "Nessuna" | `true` |
| `regole` | regole speciali oltre la misura minima (protezione, limiti di numero, fermi), solo se **certe**; altrimenti ometterlo | `"Protetta dal 2026 (Convenzione di Barcellona)…"` |
| `attenzione` | pericoli quando la si maneggia o la si mangia (spine, veleno, denti, tossine) e **cosa fare**; ometterlo se non ce ne sono di rilevanti | `"Spine velenose sulla dorsale: in caso di puntura acqua più calda possibile per 30–60 minuti"` |
| `habitat` | fondali, profondità, dove cercarla | |
| `acqua` | `"dolce"` se vive solo in fiumi e laghi, `"tutte"` se si pesca sia in mare sia in acqua dolce (anguilla, spigola); per le specie di mare ometterlo. Nei gruppi si scrive sulle **varianti**; sulla scheda del gruppo solo `"dolce"`, e solo se lo è per tutte (trota). Decide in quali elenchi appare la scheda scegliendo Mare o Acqua dolce, in cima al catalogo e nella cattura, e in quale premio per il pesce più grande gareggia (`"tutte"` conta come mare) | `"dolce"` |
| `periodo` | a parole, il periodo migliore | `"Ottobre–marzo"` |
| `mesiMigliori` | numeri dei mesi migliori, 1 = gennaio | `[9, 10, 11, 12]` |
| `riproduzione` | quando e come (in breve) | |
| `mesiRiproduzione` | i mesi in cui si riproduce, in ordine; ometterli se non si sanno | `[10, 11, 12]` |
| `mesiRiva` | i mesi in cui sta più vicino a riva, solo se è certo | `[4, 5, 6, 7, 8, 9, 10]` |
| `profondita` | una o due barre: `chi` ("Giovani" e "Adulte", o "Di solito" e "Al massimo"; si omette se è una sola), `da`, `a` in metri. Il testo di `habitat` non deve dire numeri diversi | `[{"chi": "Di solito", "da": 0, "a": 20}, {"chi": "Al massimo", "da": 0, "a": 80}]` |
| `dieta` | che cosa mangia, 1–2 righe; dove si può, la nota lega il cibo alle esche ("Per questo funzionano…") | `{"titolo": "Granchi e vermi", "nota": "Per questo funziona il granchio"}` |
| `crescita` | `eta` massima, `sessi` e `cambio` (a che età, uno o due anni) solo se cambia sesso di sicuro, `testo` | `{"eta": 11, "sessi": ["maschio", "femmina"], "cambio": [2, 3], "testo": "…"}` |
| `curiosita` | "Lo sapevi?": **tre** notizie (vedi [Biologia](#biologia)) | `{"icona": "dente", "titolo": "In Bretagna è la «bocca lastricata»", "nota": "Per i denti piatti e larghi con cui frantuma i gusci"}` |
| `comeVive` | da 1 a 4 righe, in quest'ordine: "Posizione" (sempre), "Con chi", "Si sposta", "Chi la caccia" (o "lo", "li"); si omette quello che non si sa | `{"titolo": "Con chi", "nota": "da sola o in pochi"}` |
| `parenti` | gli `id` di 1–3 specie imparentate, le più vicine prima. Di un gruppo si mette sempre la scheda del gruppo, mai una variante, e mai il proprio. Si omette se nel catalogo non ce ne sono | `["pagrus-pagrus", "dentex", "diplodus"]` |
| `tecniche` | da 1 a 4 tecniche, la più usata per prima, con i nomi già usati nel catalogo e cercate sulle fonti (vedi [Pesca](#pesca)) | `["Surfcasting", "Bolentino"]` |
| `lenze` | per ogni voce di `tecniche`, nello stesso ordine, le misure della lenza: un valore per ogni voce della tecnica (vedi [Pesca](#pesca)). Niente per le protette e per chi non si pesca apposta | `{"Surfcasting": ["4,20 m", "0,28–0,32 mm", "100–130 g", "0,25–0,30 mm, 150 cm", "n. 1–4, robusto"]}` |
| `passi` | "Come si fa": 4 passi (da 3 a 5) dal posto giusto a quando il pesce è in mano. `tipo` sceglie l'icona: `dove`, `pastura`, `esca`, `toccata`, `ferrata`, `recupero`, `dopo`, `attenzione` | `{"tipo": "toccata", "titolo": "Lasciala mangiare", "nota": "La toccata è a scatti: non ferrare subito"}` |
| `montatura` | per le app vecchie (fino alla 0.47.40): con `lenze` e `passi` quelle nuove non la mostrano. Righe `titolo`–`nota`, solo quelle che si sanno: "Amo" (o "Totanara"), "Terminale", "Dove", "La toccata" | `{"titolo": "Amo", "nota": "n. 1–4, robusto"}` |
| `quandoEsce` | `ore` buone (`alba`, `giorno`, `tramonto`, `notte`) e `mare` buono (`calmo`, `mosso`, `scaduta`), in quest'ordine; si omette quello che non si sa o non fa differenza | `{"ore": ["alba", "tramonto"], "mare": ["scaduta"]}` |
| `temperatura` | da quanti a quanti gradi l'acqua va bene a un adulto (si muove e mangia), da studi e non da FishBase; per ora solo nelle specie d'acqua dolce, non nei gruppi e nelle protette; si omette se non si trova | `[4, 19]` |
| `consigliDetti` | quali `consigli` (contati da 0) dicono solo cose che si vedono già in `montatura` e `quandoEsce`: l'app non li ripete | `[0, 2]` |
| `consigli` | per le app vecchie e per le specie senza `passi`: 3–4 consigli pratici: ami, terminali, esche, orari, posti | |
| `esche` | 2–5 esche, la migliore per prima, con i nomi di quelle spiegate in `pesca`; almeno una adatta a ogni tecnica | `["Coreano", "Cozza"]` |
| `cucina` | 1 frase: come si cucina, o se di solito si rilascia | |
| `avvisoCucina` | **obbligatorio se `cucina` parla di crudo o marinato** (anisakis): `Titolo: testo`, come nelle altre schede | `"Crudo o marinato: prima 96 ore in congelatore a −18 °C…"` |
| `alias` | **altri nomi** con cui la si scrive nel diario (minuscolo, anche dialettali) | `["orada", "oratella"]` |
| `catture` | **gli uuid** delle catture di questa specie presi dal testo dello ZIP | `["addf1b86-…"]` |

### Schede piene

`segni`, `confronti`, `inganni`, `dieta`, `crescita`, `curiosita`, `comeVive` e `parenti` riempiono "Riconoscerla" e "Biologia"; `mesiMigliori`, `quandoEsce`,
`lenze`, `passi` ed `esche` "Pesca". Segni, curiosità, "Come vive", frase e tipo della cucina ci sono in **tutte** le schede, comprese quelle dei gruppi e
delle varianti: se mancano il test si ferma. "Quanto pesa", "Con la stessa lenza", "Come la prendete voi" e la tabella delle catture si calcolano da soli.

- **Fonte dei dati**: le schede ARTFIMED della FAO,
  `https://www.fao.org/fi/static-media/FI/CDrom/ARTFIMED/ArtFiWeb/descript/Species/CODICE.HTML` (codice = 3 lettere della
  famiglia, 2 del genere, 3 della specie: orata = `SPASPAUR`), e gli studi sul Mediterraneo. **Solo fatti controllati**, scritti con parole
  nostre: quello che non si trova o su cui le fonti non sono d'accordo si omette. Il sito della FAO a volte non risponde: allora solo gli studi.
  Per l'acqua dolce, che lì non c'è, studi e carte ittiche. Un'enciclopedia da sola non basta: rileggendo le schede ci si sono trovati diversi errori.
- **`punto`**: larghezza e altezza della foto da 0 a 1, da sinistra e dall'alto; il numero va **accanto** al segno, non
  sopra. Se si cambia la foto i punti vanno rifatti. Un segno che nella foto non si vede non va segnato a caso: sceglierne un altro. Guardare il risultato nella web app (`npm run dev`).
- **`confronti` si scrive una volta sola**: nella scheda dell'altra specie si vede da solo, a colonne scambiate. Le
  specie confrontate spariscono da "Da non confondere con"; `confusione` resta scritto per le versioni vecchie dell'app.
- La prima colonna è stretta: una o due parole ("Coda", "Pinne ventrali"), al massimo una decina di lettere l'una.
- Le note non hanno il punto in fondo.

### Biologia

- **`curiosita`**: tre notizie da raccontare a chi sta accanto, che **non ripetono** quello che c'è già nella scheda (segni, dieta,
  riproduzione, crescita). Vanno bene il nome, i record, i sensi, la storia, i trucchi, il corteggiamento. Il titolo è il fatto (fino a 44
  lettere), la nota lo spiega in una riga (fino a 92), con parole nostre. Una notizia sorprendente vuole una seconda fonte; se non la trova si
  cambia notizia. Niente orari (sono in "Quando esce"), nomi dialettali, stato di conservazione, consigli su come liberarla. La stessa notizia non può
  stare in due schede: il gruppo ne ha tre sue, diverse da quelle delle varianti.
- **`icona`**: uno dei nomi di `DisegniSchede.kt`, che ha gli stessi disegni di `web/src/ui.tsx` (il test controlla che siano uguali). Si sceglie
  quella che racconta la notizia, possibilmente tre diverse. Prima di disegnarne una nuova guardare se ne va bene una che c'è.
- **Sagoma in "Quanto pesa"**: la sceglie l'app dal genere (la prima parola di `scientifico`). Per calamari, seppie, polpi, granchi, gamberi e
  piccione c'è la loro, per tutti gli altri un pesce. Se il genere è nuovo e non è un pesce va aggiunto a `SAGOME`, in `SchedaPiena.kt` e in
  `web/src/dati/schedaPiena.ts`.
- **`comeVive`**: in minuscolo, poche parole. "Posizione" è l'altezza nell'acqua o il riparo ("sul fondo", "in tana di giorno, fuori di notte").
  Quello che dice "Come vive" non si ripete nel `testo` di `crescita`.
- **`parenti`**: aggiungendo una specie, metterla anche tra i parenti di quelle vicine, se sono meno di tre.

### Pesca

La sezione `"pesca"` di `specie.json` ha quello che è uguale per tutte le specie: le `tecniche` con il disegno della lenza e
le `esche` spiegate. Ogni specie ci mette le sue misure e i suoi passi; "Con la stessa lenza" si calcola da solo (stessa
tecnica, filo e piombo simili, un'esca e un mese in comune).

- **I metodi si cercano sulle fonti** (riviste e siti di pesca), specie per specie, prima di scriverli: mai per somiglianza con
  un'altra scheda. Al polpo, scritto così, mancava la polpara. Se non si trova niente di specifico lo si dice all'utente.
- **`lenze`**: i valori vanno nell'ordine delle `voci` della tecnica (canna, filo, piombo, terminale, amo…; ogni tecnica ha le
  sue). Le misure dipendono dalla specie **e** dalla tecnica: vanno controllate su almeno una fonte, e devono tornare con
  quelle di una specie simile per peso e bocca. Intervalli con il trattino lungo e la virgola ("0,20–0,25 mm", "80–120 g"), la lunghezza del terminale
  in centimetri; valori corti, al massimo 60 caratteri. Il filo del terminale va scritto in millimetri con due decimali, se no
  la specie resta fuori da "Con la stessa lenza" (giusto per chi ha il cavetto d'acciaio).
  Nelle lenze leggere il filo non è mai più sottile del finale: se si incaglia deve rompersi il finale (il test lo controlla; fuori
  traina, surfcasting, grongo e murene).
- **`passi`**: titolo breve e una riga di nota, senza punto in fondo; niente che si veda già nella lenza. Le esche e le tecniche
  nominate devono essere quelle della scheda, anche nei passi presi dal gruppo. Se punge, morde o ha
  il veleno un passo è `attenzione`.
- **Protette**: né `lenze` né `passi`. Quelle che si pescano solo per sbaglio (pastinache, spinaroli) hanno i `passi`, che dicono
  come si slama e si libera, ma non `lenze`.
- **Un'esca nuova** vuole la sua voce in `esche`: `id`, `nome`, `breve` (una riga), `icona` (linee in un quadrato di 34), `disegno`
  largo 380 e alto 160, tre passi di `innesco` e tre `righe` (dove si trova, come si tiene, quanto dura); `finta: true` per gli
  artificiali. Va aggiunta anche alle `esche` delle tecniche in cui si usa.
- **Una tecnica nuova** vuole `nome`, `breve` (al massimo 12 lettere, per il selettore), 4 o 5 `voci`, `testo`, `esche` e il
  `disegno`: `punti` sono i posti dei numeri, uno per voce, vuoti (`[]`) se nel disegno la voce non ha un posto; `tratti` sono
  coppie stile–linee, e gli stili sono quelli che le app sanno colorare (`Lenza.kt` e `.disegno-pesca` in `stile.css`).
  Per il filtro del catalogo va messa anche fra "Dalla riva", "Dalla barca" o "Fiumi e laghi" in `FiltriCatalogo.kt` e
  `filtriCatalogo.ts` (nelle app già installate finisce sotto "Altre"); lo controlla `FiltriCatalogoTest`.

Il test `FileCatalogoTest` controlla tutto questo. I disegni si guardano nella web app (`npm run dev`).

### Cucina e ricette

La sezione `"cucina"` in fondo a `specie.json` riempie la parte "Cucina" della scheda e "Cucinala" nella cattura. Una
ricetta si scrive una volta sola e vale per tutte le specie elencate in `specie`. Per una specie nuova che si può tenere:

1. **`tipi`**: aggiungere il suo `id` (e quello del gruppo e di ogni variante) a **un solo** tipo, quello dei pesci che si trattano allo stesso modo (bianchi da
   porzione, azzurri, molluschi, squaletti e razze…). `aPersona` sono i grammi di pesce **intero** a testa, `voci` che cosa fare appena preso;
   l'icona di ogni voce dipende da come comincia il titolo ("Ghiaccio…", "Via…", "Mai…"): usare gli stessi inizi delle altre.
2. **`ricette`**: aggiungere il suo `id` alle ricette che le stanno bene, di solito da 8 a 15 (la scheda le
   mostra tutte): almeno un primo, una al forno, una in padella o in umido. Ogni specie o gruppo deve avere almeno un
   piatto suo, che valga per poche altre: se non c'è si scrive, con le dosi controllate su almeno una fonte e con parole
   nostre. Nel file le ricette vanno da quelle per poche specie a quelle per tante: la scheda le mostra in quest'ordine.
   - `ingredienti` senza il pesce (lo aggiunge l'app con il peso giusto): `n` è per le `persone` della ricetta, senza `n`
     è "quanto basta"; `unita` `g` o `ml`, oppure una che si conta, con `unitaPlurale`;
   - `taglio` al maschile ("Intero, eviscerato e squamato"): l'app lo mette al femminile;
   - `nome` che comincia con "Al", "Alla", "In", "Con"… se si aggiunge a quello della specie ("Orata al sale"),
     altrimenti un nome intero ("Brodetto"); da 3 a 6 `passi`, con il punto in fondo;
   - `descrizione`: due o tre frasi (100–230 caratteri) su com'è il piatto finito, da leggere prima degli ingredienti. Che
     cosa arriva in tavola, che sapore e che consistenza ha, se si mangia caldo o freddo, da dove viene se è certo. Vale per
     tutte le specie della ricetta, quindi "il pesce" o "i pezzi", e non ripete i passaggi.
3. **Specie da liberare** (protette, vietate a chi pesca per sport, che si confondono con una protetta): niente ricette, ma la
   parte "Cucina" c'è lo stesso. Il suo tipo ha `aPersona: 0`, `voci` che dicono come si libera e `alPosto` con due o tre
   specie (meglio i gruppi) da cucinare invece. Quella che in pescheria si trova d'allevamento (l'anguilla) ha le ricette
   e `comprata: true`: dosi a peso, e niente "Cucinala" nella cattura.
4. **Crudo e marinate**: il primo passo è sempre "96 ore in congelatore a −18 °C", e tutte le specie di quella ricetta
   hanno `avvisoCucina`.
5. Le regole di squali, razze e anguilla cambiano spesso: controllarle ogni volta (guida LIFE European Sharks, decreti
   MASAF). Dal 5 giugno 2027 i palombi non si possono più tenere: quel giorno diventano `protetta` e perdono le ricette.

Regole:
- **Tono**: italiano semplice e pratico, frasi brevi, niente gergo da biologi; come le schede esistenti. Da guardare più che da leggere. Le etichette
  non sono colloquiali ("Posizione", non "Dove sta").
- **Per chiunque**: l'app andrà sugli store, quindi i testi devono andare bene a chi non conosce il gruppo: niente nomi di persone,
  posti di casa o battute fra amici.
- **Solo quello che l'app sa**: niente consigli sull'acqua torbida, perché il meteo non la conosce.
- **`pesoLunghezza`** (obbligatorio): serve a stimare il peso dalla misura (e nel dettaglio di una cattura la
  lunghezza dal peso, se manca), il peso tipico della scheda, l'avviso dei
  5 kg per uscita e il record "pesce più grande". Si prende dalla pagina della specie su FishBase,
  `https://www.fishbase.se/summary/Genere-specie.html`, riga **"Bayesian length-weight: a=0.01202 (…), b=3.02 (…),
  in cm total length"**: copiare `a` (5 decimali) e `b` (2 decimali), senza gli intervalli. FishBase la dà per tutte
  le specie (se mancano studi sulla specie, la ricava dal genere e dalla forma del corpo). Controllo veloce: con la
  taglia comune il peso deve tornare plausibile (es. orata di 30 cm ≈ 0,35 kg).
  Per calamari, seppie e altri cefalopodi i valori sono su **SeaLifeBase** (`https://www.sealifebase.se/summary/Genere-specie.html`,
  link "Length-weight"): scegliere una relazione del Mediterraneo; la lunghezza è quella del **mantello**, da dire nella scheda.
  Da FishBase e SeaLifeBase si prendono **solo** `a` e `b`: niente testi, foto o tabelle (sono CC BY-NC, non
  commerciale). La fonte è già citata una volta per tutte in `CREDITI.md`, sezione "Parametri peso-lunghezza".
- **Misura minima**: solo valori sicuri (Reg. UE 1967/2006 allegato III e, per la pesca sportiva italiana, D.P.R. 1639/1968).
  Se non c'è una misura di legge, `null` (l'app mostra "Nessuna"). Nel dubbio dirlo all'utente.
  Per le specie d'**acqua dolce** sempre `null`: misura e periodi di divieto li decide la regione, a volte il singolo lago o
  fiume, e cambiano ogni anno. L'app mostra "Regionale" e in `regole` si scrive di guardare il regolamento del posto; restano
  da scrivere le regole che valgono ovunque (specie protette, specie invasive dell'elenco europeo).
- **Tecniche** già usate (riusarle se vanno bene): Bolentino, Bolentino leggero, Bolognese, Inglese, Surfcasting,
  Beach ledgering, Pesca a fondo, Spinning, Light rockfishing, Canna fissa, Traina, Eging, Polpara da riva e Polpara dalla barca (solo per i polpi),
  Vertical jigging (il jig dalla barca: Spinning è solo quello che si lancia), Amettiera (con l'esca "Sabiki"), Lenza e retino (granchi e
  gamberi); in acqua dolce anche Pesca a mosca, Pesca al tocco, Tremarella, Carpfishing.
  Drifting non ha il disegno della lenza: si scrive solo per chi non ha `lenze` (verdesca, mako, pastinaca viola). Per una specie che ci si pesca
  apposta va prima aggiunta la tecnica in `pesca`.
- **Regole della pesca sportiva in mare** (D.P.R. 1639/1968, art. 138 e 140) da rispettare in lenze, passi e consigli: al massimo tre ami
  con la canna e sei a bolentino; niente lampade per attirare il pesce (le luci dei porti vanno bene).
- **`alias` + `catture` sono obbligatori**: è così che app e web app collegano da sole le catture "da schedare" alla
  scheda nuova (per uuid o per nome), senza che nessuno debba modificarle a mano.
  - In `alias` mettere il nome scritto a mano nello ZIP (se diverso da `nome`) e le varianti comuni.
  - Un alias non deve comparire in due schede diverse.
- **Maschile o femminile**: l'app lo capisce dalla prima parola del `nome`: se finisce in "a" è femminile ("la prendete", "cucinala"). Un maschile in
  "a" va aggiunto alle eccezioni (oggi Barracuda e Lucioperca) in `Cucina.kt` e in `web/src/dati/cucina.ts`.
- **Gruppi di specie simili** (cefalo, sarago, sciarrano, gallinella, tordo, bavosa, sugarello, palombo, sogliola, pagello, seppia, calamaro, totano, menola, aguglia, dentice, spigola, triglia, barracuda, murena, razza, leccia, grongo, ombrina, scorfano, spinarolo, sgombro, rombo, cernia, gattuccio, pastinaca, tonnetto, polpo, moscardino, ghiozzo, donzella, tracina, sardina, latterino, pesce palla, pesce coniglio, torpedine, aquila di mare, musdea, rana pescatrice, trota, barbo, salmerino, gambero d'acqua dolce): quando nel catalogo ci sono più specie che chi
  pesca chiama con lo stesso nome, si fa una **scheda del gruppo** (`id` = famiglia o genere, `nome` **al singolare**
  come le altre schede: "Cefalo", non "Cefali"; descrizione e riconoscimento comuni, "come capire quale" nel riconoscimento) e ogni specie è una
  **variante** con `gruppo` e `segno`. Il nome generico, singolare e plurale ("cefalo", "cefali", "muggine"), va negli `alias` del gruppo, non delle
  varianti; il `confusione` delle varianti non ripete le altre varianti (le mostra già "Tutte le varianti").
  La scheda del gruppo non conta come specie e raccoglie le catture "non so quale". Si scrive per intero come le altre, con quello che vale per tutte
  le varianti. Tra i `parenti` delle altre specie va messo il gruppo, non le sue varianti.
  In `misuraMinimaCm` del gruppo va **la più alta** delle varianti (`null` se nessuna ne ha una); se non è uguale per tutte,
  in `regole` si scrive quale vale per ognuna. L'app guarda le varianti: scrive il numero solo se è lo stesso per tutte, se no
  "Con minima" (o "Una protetta"), e la misura sta accanto a ogni variante.

### Quando serve anche un'app nuova

Di solito basta il catalogo. Serve un'app nuova, oltre alla web app, solo se si tocca il codice:

- un'**icona** nuova per le curiosità (`DisegniSchede.kt` e `ui.tsx`): le app vecchie al suo posto mostrano un pesce;
- un genere nuovo che non è un pesce (`SAGOME`): le app vecchie disegnano un pesce in "Quanto pesa";
- un nome maschile che finisce in "a" (eccezioni di `femminile`): le app vecchie scrivono "la prendete";
- uno **stile** nuovo nei disegni di tecniche ed esche: le app vecchie non lo sanno colorare.

In questi casi dirlo all'utente: il catalogo si può pubblicare subito, il dettaglio arriva con l'app dopo.

## 5. Il badge a livelli per specie (sempre)

Ogni specie o gruppo del catalogo ha il suo **badge per specie** (bronzo, argento, oro, leggendario, con le soglie
in `SOGLIE` di `design/badge/per_specie.py`, oggi 1, 10, 30 e 50 pesci presi). Le cornici d'alloro sono quelle dei
traguardi; cambia solo la specie al centro. Le varianti di un gruppo contano tutte nel badge del gruppo, insieme alle
catture "non so quale": una nuova variante di un gruppo che c'è già **non** ha bisogno di niente. Il piccione no.

Per una specie nuova che non è una variante (o per un gruppo nuovo):

1. **Sprite**: in `design/badge/per_specie.py`, la specie di profilo verso destra in pixel art, come le altre
   (righe di caratteri con la sua tavolozza, coda `t` a sinistra, occhio `E`/`w`), al massimo 32×19 pixel, con i segni
   che la fanno riconoscere (bande, macchie, pinne, colori). Se è già disegnata in `specie.py`, si usa quella.
2. **Elenco**: aggiungere la riga in `PER_SPECIE` (id della specie o del gruppo, sprite, tavolozza, nome al singolare,
   plurale e se è femminile, per la descrizione "Orate prese").
3. **Anteprima all'utente** del badge in oro, poi l'esportazione con `python design/badge/esporta.py`: senza la
   riga l'esportazione si ferma e dice quale specie manca (e lo controlla anche il test). Non serve un'app nuova.

## 6. Il badge del titolo (solo se l'utente lo chiede)

Molte specie (o gruppi di specie) hanno il loro **titolo**: lo tiene per un anno chi ne prende di più nel gruppo, come
"Duca delle bavose" o "Zar delle aguglie". **Per le specie nuove il titolo non si crea di propria iniziativa**: si fa
solo quando l'utente lo chiede (deciso dall'utente il 21/12/2026, dopo gli 8 titoli del catalogo v23). Le varianti di
un gruppo contano nel titolo del gruppo: per esempio una nuova specie di cefalo va in "Imperatore dei cefali".
Quando l'utente chiede un titolo nuovo, si procede così:

1. **Nome**: un titolo nobiliare o di comando che non sia già usato (oggi ci sono Duca, King, Barone, Principe,
   Imperatore, Conte, Sua Maestà, Capobranco, Marchese, Zar, Signore, Visconte, Maharaja, Arciduca, Doge, Faraone,
   Shogun, Khan, Ammiraglio, Gran Maestro, Sultano), seguito da "dei/delle" + la specie
   al plurale. Niente forme al femminile.
2. **Disegno**: in `design/badge/titoli_specie.py`, una funzione `nome_specie(anno=None)` in pixel art, nello stile
   degli altri titoli:
   - una **cornice** diversa da tutte le altre (oblò, mosaico, scudo, uovo Fabergé…), legata al mondo della specie;
   - il **copricapo** del titolo (corona, berretto…), anche questo diverso dagli altri;
   - la **specie** al centro: lo sprite va in `design/badge/specie.py`, con la sua tavolozza;
   - alla fine, solo `if anno:`, il **nastro con l'anno** (`nastro(im, cx, y, anno, …)`): deve stare tutto dentro il
     disegno (lo controlla il test), quindi si lascia spazio in basso.
3. **Anteprima all'utente prima di usarlo**: aggiungere la funzione alla lista `TITOLI_SPECIE` in fondo al file, poi
   `python design/badge/foglio.py CARTELLA titoli-nuovi titoli_specie TITOLI_SPECIE 2 6 anno` con CARTELLA la
   cartella appunti (scratchpad), e mandare l'immagine `titoli-nuovi.png`. Si va avanti solo con l'ok.
4. **Esportazione**: aggiungere la riga in `TITOLI` di `design/badge/esporta.py` (id del badge, funzione, nome,
   descrizione come "Più orate prese nell'anno.", **id della specie o del gruppo** del catalogo, minimo 1), poi:

```
python design/badge/esporta.py
```

   Scrive i PNG in `catalogo/img/badge/` e la sezione `"badge"` di `catalogo/specie.json` (posizione e colori del
   nastro compresi). Non si modifica a mano. Non serve un'app nuova: il titolo arriva con il catalogo.
5. Il titolo compare nell'app dal primo pesce di quella specie preso nel gruppo e va a chi ne ha presi di più
   nell'anno, senza un minimo.

## 7. Versione, controllo, pubblicazione

1. Aumentare di 1 `versione` **sia** in `catalogo/specie.json` **sia** in `catalogo/versione.json`
   (le app scaricano il catalogo solo se il numero cresce). Vale anche dopo un APK di prova: se dopo averlo mandato si cambia ancora qualcosa,
   il numero sale di nuovo, se no quel telefono non lo scarica.
2. Controllare:

```
./gradlew :shared:jvmTest
```

   Verifica JSON valido (anche campi scritti male), id unici, foto e crediti, mesi validi, versioni uguali, alias e uuid non ripetuti tra schede, specie
   citate che si aprono (punto 2), schede piene (segni, curiosità, "Come vive", parenti), lenze e passi, ricette e tipo della cucina, badge con
   l'immagine e uno per ogni specie o gruppo. **Non** controlla se quello che c'è scritto è vero: quello lo fanno le fonti.
3. Aprire la scheda nella web app (`npm run dev` in `web/`), tutte e quattro le parti: numeri dei segni accanto al punto giusto, nessuna frase che ripete
   un'altra, parenti che si aprono.
4. Guardare il diff: devono cambiare solo la versione, le schede nuove, le aggiunte a quelle che c'erano (alias, catture, parenti), ricette e
   tipi, i badge per specie nuovi e l'eventuale titolo nuovo.
5. Commit e push, con un messaggio come `Catalogo vN: orata e bavosa gattorugine`, poi
   `strumenti/aggiorna-pubblico.sh "Catalogo vN: orata e bavosa gattorugine"`, che copia il catalogo nel repository
   pubblico da cui lo scaricano app e web app.
6. Verificare che sia online (la cache di GitHub può metterci qualche minuto):
   `https://raw.githubusercontent.com/Ale1Casta/Hook-Gang/main/catalogo/versione.json`.

Non serve un APK nuovo (salvo i casi [qui sopra](#quando-serve-anche-unapp-nuova)): app e web app scaricano il catalogo da sole alla prossima apertura, collegano le catture e la
voce sparisce dalle "specie da schedare".

## 8. Cosa dire all'utente

- Quale specie è ogni voce e su che cosa ci si è basati (segni nella foto, oppure il nome).
- **Quali varietà ci sono** e quali si sono lasciate fuori, con il motivo (punto 2).
- **Quali specie citate non sono nel catalogo**, chiedendo se aggiungerle.
- Per i nomi generici: quale specie si è scelta e la richiesta di una foto per confermare.
- Se si è usata una foto da Wikimedia Commons o iNaturalist (solo per le voci senza foto).
- In quale badge per specie conta (il suo, nuovo, con l'anteprima, o quello del gruppo) e in quale titolo di gruppo,
  se c'è; il titolo nuovo (nome e anteprima) solo se l'utente l'ha chiesto.
- Che cosa non si è trovato o ha una fonte sola (metodi di pesca, curiosità, misure): meglio dirlo che lasciarlo credere controllato.
- Se per un dettaglio serve anche un'app nuova.
- Un'immagine della scheda nuova, e poi la nuova versione del catalogo e che è online.
