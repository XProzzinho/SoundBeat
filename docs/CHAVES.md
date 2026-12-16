# Login e chaves de uso do SoundBeat

O SoundBeat pede **e-mail e senha**. Cada conta nova só entra depois de usar uma **chave de uso**.
Uma chave vale para uma conta só. Tudo fica no Firebase (Authentication + Firestore).

Cada chave tem um **prazo**: 30 dias, 90 dias, 1 ano ou vitalício. O prazo começa a contar no dia em que a
chave é usada. Quando passa, o SoundBeat mostra **"Seu acesso venceu"** e a pessoa coloca uma chave nova.
As chaves são criadas pelo app **SB Chaves** (repositório [SoundBeat-uso](https://github.com/XProzzinho/SoundBeat-uso)).

Se o APK for gerado sem as configurações do Firebase, o login fica desligado e o app abre direto.

## Configurar uma vez (pelo celular, no navegador)

1. Em https://console.firebase.google.com crie um projeto (ou use um que você já tem).
2. **Authentication > Método de login**: ligue **E-mail/senha**.
3. **Firestore Database > Criar banco** (modo produção). Depois, em **Regras**, cole o conteúdo de
   [`firebase/firestore.rules`](../firebase/firestore.rules) e toque em **Publicar**.
4. **Configurações do projeto (engrenagem) > Geral**: copie a **Chave de API da Web** e o **ID do projeto**.
5. No GitHub, no repositório SoundBeat: **Settings > Secrets and variables > Actions > New repository secret**:
   - `FIREBASE_API_KEY` = a chave de API da Web
   - `FIREBASE_PROJECT_ID` = o ID do projeto
6. Gere o APK de novo (Actions > Gerar APK > Run workflow, ou um commit no `main`).

### Virar administrador (para o app de chaves)

1. Crie sua conta no SoundBeat (ou em Authentication > Usuários > Adicionar usuário).
2. Copie o **UID** da sua conta em Authentication > Usuários.
3. No Firestore, crie a coleção `admins` com um documento cujo **ID é o seu UID** (pode ter um campo qualquer, ex. `nome`).

Para a sua própria conta entrar no SoundBeat, crie uma chave à mão no Firestore (veja o formato abaixo) e use no app.

## Onde as chaves ficam

### `chaves/{CHAVE}`
O **ID do documento é a própria chave**, em letras maiúsculas (ex.: `SB-7KQ2-M9TX-4HWD`).

| campo      | tipo      | quem preenche                 |
|------------|-----------|-------------------------------|
| `usada`    | boolean   | app de chaves cria com `false`; o SoundBeat muda para `true` |
| `dias`     | número    | app de chaves: 30, 90, 365. `0` ou sem o campo = **vitalícia** |
| `nota`     | string    | app de chaves (opcional, ex.: "para o João") |
| `criadaEm` | timestamp | app de chaves                 |
| `uid`      | string    | SoundBeat, quando a chave é usada (conta que usou) |
| `email`    | string    | SoundBeat, quando a chave é usada |
| `usadaEm`  | timestamp | SoundBeat, hora do servidor   |

Pode pôr campos extras na criação; o SoundBeat não mexe neles.

### `contas/{uid}`
Criada pelo SoundBeat junto com o uso da chave: `email`, `chave`, `ativa` (true), `dias` (o prazo da chave),
`inicio` e `criadaEm` (hora do servidor).

**Quando vence:** `venceEm`, se existir; senão `inicio + dias` (sem `inicio`, vale `criadaEm`). `dias` 0 ou sem o campo = vitalício.

- **Renovar pelo app de chaves:** ele grava `venceEm` (soma o prazo ao vencimento atual, ou a partir de hoje se já venceu).
  "Deixar vitalício" grava `dias = 0` e apaga `venceEm`.
- **Renovar com chave nova (no SoundBeat):** a pessoa coloca uma chave livre na tela "Seu acesso venceu".
  O app troca `chave`, `dias` e `inicio` (agora) e apaga `venceEm`, no mesmo envio que marca a chave nova como usada.
- A própria pessoa **não consegue** mudar o prazo de outro jeito: as regras só deixam trocar por uma chave nova e livre,
  com o prazo dessa chave e começando na hora do servidor.
- Para **bloquear** uma pessoa: mude `ativa` para `false`. O app confere a cada 6 horas (quando tem internet).
- O vencimento é conferido pela hora do servidor; sem internet o app usa a última hora certa que guardou.

## Formato da chave

`SB-XXXX-XXXX-XXXX`, com letras e números sem os que confundem:
`ABCDEFGHJKLMNPQRSTUVWXYZ23456789` (sem I, O, 0 e 1).
O SoundBeat aceita qualquer chave de 4 a 40 caracteres com `A-Z`, `0-9` e `-`; ele tira espaços e passa para maiúsculas.

## Como o app de chaves cria uma chave

O app de chaves entra com a conta de administrador e grava o documento. Pelas APIs REST (sem biblioteca):

1. Entrar:
   ```
   POST https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=API_KEY
   {"email":"...","password":"...","returnSecureToken":true}
   ```
   Guarde o `idToken` da resposta.
2. Criar a chave (o `documentId` é a chave):
   ```
   POST https://firestore.googleapis.com/v1/projects/PROJETO/databases/(default)/documents/chaves?documentId=SB-7KQ2-M9TX-4HWD
   Authorization: Bearer ID_TOKEN
   {"fields":{"usada":{"booleanValue":false},"dias":{"integerValue":"30"},"criadaEm":{"timestampValue":"2026-12-15T22:00:00Z"}}}
   ```
   Se responder 409, essa chave já existe: sorteie outra.
3. Listar chaves: `GET .../documents/chaves?pageSize=100` (com o mesmo `Authorization`).
4. Apagar uma chave: `DELETE .../documents/chaves/SB-7KQ2-M9TX-4HWD`.
5. Bloquear uma conta: `PATCH .../documents/contas/UID?updateMask.fieldPaths=ativa` com
   `{"fields":{"ativa":{"booleanValue":false}}}`.

Se o app de chaves for feito em Flutter, dá para usar `firebase_auth` + `cloud_firestore` com o mesmo projeto
(`collection('chaves').doc(chave).set({'usada': false, 'dias': 30, 'criadaEm': FieldValue.serverTimestamp()})`).

Sortear uma chave (Kotlin):
```kotlin
val letras = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
val r = java.security.SecureRandom()
fun bloco() = (1..4).map { letras[r.nextInt(letras.length)] }.joinToString("")
val chave = "SB-${bloco()}-${bloco()}-${bloco()}"
```

## Como o SoundBeat usa a chave

1. Cria a conta (ou entra) com e-mail e senha.
2. Lê `chaves/{CHAVE}`: não existe → "chave não existe"; `usada == true` → "já foi usada".
3. Num único envio (`documents:commit`), marca a chave como usada e cria `contas/{uid}` com o prazo da chave.
   As regras só deixam isso passar se a chave estava livre, a conta ainda não tinha chave e o prazo é o da chave.
4. A cada 6 horas (e toda vez que o app abre, sem internet também) confere se o prazo passou.
5. Se a conta foi criada mas a chave falhou, na próxima vez o app pede só a chave.
