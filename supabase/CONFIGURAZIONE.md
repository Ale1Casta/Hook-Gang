# Configurare Supabase per Hook Gang

Progetto: `https://ddtwgrotpeskcivkhzbx.supabase.co`

1. **Database:** SQL Editor → New query → incolla `schema.sql` → Run (già fatto).
   Per un database già creato, gli aggiornamenti si eseguono allo stesso modo uno per volta
   (l'ultimo: `letture.sql`, perché le catture già viste siano le stesse su app e web app; prima `novita.sql`, per scaricare solo le novità e il pallino delle catture nuove).
2. **Email via Gmail:** serve perché il codice di accesso arrivi agli amici. Con il server
   email predefinito di Supabase arriva solo agli indirizzi del team del progetto.
3. **Modelli delle email:** perché nell'email ci sia il codice di 6 cifre e non un link.

## 1. Password per le app di Google (5 minuti)

Puoi usare il tuo Gmail o crearne uno apposta (per esempio "hookgang…@gmail.com").
Gli amici vedranno questo indirizzo come mittente.

1. Apri <https://myaccount.google.com/security> con l'account Gmail che spedirà le email.
2. Attiva la **Verifica in due passaggi**, se non è già attiva.
3. Apri <https://myaccount.google.com/apppasswords>.
4. Come nome scrivi `Supabase` e premi **Crea**.
5. Google mostra una password di 16 lettere (4 gruppi da 4). Copiala: si vede una volta sola.
   **Non mandarla in chat**: va solo nel campo di Supabase del passo 2.

## 2. SMTP su Supabase

Dashboard del progetto → **Authentication** → **Emails** → scheda **SMTP Settings**
→ attiva **Enable custom SMTP** e compila:

| Campo           | Valore                                   |
|-----------------|------------------------------------------|
| Sender email    | l'indirizzo Gmail del passo 1            |
| Sender name     | `Hook Gang`                              |
| Host            | `smtp.gmail.com`                         |
| Port number     | `465`                                    |
| Username        | l'indirizzo Gmail del passo 1            |
| Password        | la password di 16 lettere (senza spazi)  |

Premi **Save changes**.

## 3. Modelli delle email

Sempre in **Authentication** → **Emails** → scheda **Templates**. Si cambiano due modelli:
**Confirm signup** (lo riceve chi entra per la prima volta) e **Magic Link** (le volte dopo).
In entrambi sostituisci tutto il testo così:

**Subject:**

```
Il tuo codice Hook Gang: {{ .Token }}
```

**Body:**

```html
<h2>Hook Gang</h2>
<p>Il tuo codice per entrare è:</p>
<p style="font-size:32px;font-weight:bold;letter-spacing:6px">{{ .Token }}</p>
<p>Scrivilo nell'app, nella scheda Classifica. Vale un'ora.</p>
<p style="color:#888">Se non hai chiesto tu il codice, ignora questa email.</p>
```

Premi **Save changes** su ciascuno.

## Facoltativo

- **Authentication → Rate Limits:** "Rate limit for sending emails" è di 30 email all'ora.
  Per un gruppo di amici basta.
- **Authentication → Sign In / Providers → Email:** "Email OTP Length" deve restare 6
  (l'app accetta anche codici più lunghi).
- Il progetto gratuito va in pausa dopo una settimana senza attività. L'azione GitHub
  `.github/workflows/supabase-sveglia.yml` lo chiama ogni 3 giorni. Non servono segreti:
  usa la chiave "publishable", che non è segreta.
