# Contas do SoundBeat

O SoundBeat pede **e-mail e senha**. Não tem mais chave de uso: qualquer pessoa toca em **Criar conta grátis**,
coloca e-mail e senha e já entra, com acesso vitalício.

O dono acompanha todo mundo pelo **painel do SoundBeat** (repositório [SoundBeat-uso](https://github.com/XProzzinho/SoundBeat-uso)):

- o **e-mail** da pessoa;
- se ela está **online agora** (o app avisa a cada 1 minuto enquanto está aberto ou tocando música);
- **quanto tempo** ela já usou o app no total;
- se ela é **ativa** (usou nos últimos 7 dias), **pouco ativa** (nos últimos 30 dias) ou **parada**;
- a versão do app e o aparelho.

Pelo painel o dono ainda pode **desativar** uma conta ou colocar um **prazo** de uso.

## Configurar uma vez (pelo celular, no navegador)

1. Em https://console.firebase.google.com abra o projeto do SoundBeat.
2. **Authentication > Método de login**: ligue **E-mail/senha**.
3. **Firestore Database > Regras**: cole o conteúdo de [`firebase/firestore.rules`](../firebase/firestore.rules) e toque em **Publicar**.
   Sempre que este arquivo mudar, cole de novo.
4. No GitHub, **Settings > Secrets and variables > Actions**: `FIREBASE_API_KEY` (Chave de API da Web, começa com `AIza`)
   e `FIREBASE_PROJECT_ID`.
5. **Dono:** no Firestore, coleção `admins`, documento com o **ID igual ao UID** da sua conta (Authentication > Usuários).

## `contas/{uid}`

| campo        | quem grava | o que é |
|--------------|------------|---------|
| `email`      | SoundBeat  | e-mail da conta |
| `ativa`      | SoundBeat cria `true`; o dono muda | `false` = bloqueada (sai em até 15 minutos) |
| `dias`, `inicio`, `criadaEm` | SoundBeat | `dias` 0 = vitalício |
| `venceEm`    | o dono     | prazo de uso (opcional) |
| `vistoEm`    | SoundBeat, a cada minuto | última vez online (hora do servidor) |
| `minutosUso` | SoundBeat, soma 1 por minuto | tempo total de uso |
| `versao`, `aparelho` | SoundBeat | versão do app e modelo do celular |

Contas antigas, que usaram chave, continuam funcionando (o campo `chave` só fica guardado).
Quem criou conta antes e nunca usou chave entra direto na próxima vez que abrir o app.
