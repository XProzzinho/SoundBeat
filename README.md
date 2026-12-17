# SoundBeat

App de música (busca no YouTube) que toca no celular ou manda pro BeatTV pelo BeatPlay.

Baixar: https://github.com/XProzzinho/SoundBeat/releases/latest/download/SoundBeat.apk

Conta (e-mail e senha, sem chave) e o painel do dono: veja [docs/CONTAS.md](docs/CONTAS.md).

## Bloquear versões antigas

No arquivo [`versao-minima.txt`](versao-minima.txt) fica a versão mais velha que ainda funciona (ex.: `1.36`).
Quem estiver numa versão abaixo dela vê a tela "Aplicativo desatualizado" com o botão para atualizar.
Para bloquear as versões antigas, edite o arquivo no GitHub e coloque o número da versão mais nova
(o que aparece em Releases, ex.: `v1.40` -> `1.40`). `0` desliga o bloqueio.
O app confere ao abrir e a cada 15 minutos. A versão mais nova publicada nunca é bloqueada.
Só as versões 1.36 em diante têm essa tela; as anteriores não obedecem.

O Lumi TV antigo está guardado no ramo `lumi-tv`. A pasta `listas/` continua sendo atualizada.
