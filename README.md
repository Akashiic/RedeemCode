# AkashicRedeemCode

Sistema de resgate de códigos para **Crucible 1.7.10** com interface própria, feito do zero para substituir o mRedeem.

Um único jar roda nos dois lados:

- **Servidor (Crucible):** códigos em banco (SQLite ou MySQL), resgate atômico, limite de tentativas, histórico, recompensas pendentes e comandos de administração.
- **Cliente:** tela "Resgatar código" com texturas em alta resolução, fonte TrueType e estados de carregando, sucesso e erro. Não depende do CustomNPC+.

![Tela de resgate](docs/screens/tela-idle.png)

| Digitando | Carregando | Sucesso | Erro |
|---|---|---|---|
| ![](docs/screens/tela-typing.png) | ![](docs/screens/tela-loading.png) | ![](docs/screens/tela-success.png) | ![](docs/screens/tela-error.png) |

## Instalação

1. Coloque `AkashicRedeemCode-<versão>.jar` na pasta `mods/` do **servidor** e do **cliente**.
2. Inicie o servidor uma vez para gerar `config/akashicredeemcode.cfg`.
3. Por padrão o banco é SQLite (`config/akashicredeemcode.db`). O Crucible já traz os drivers do SQLite e do MySQL.

Jogadores sem o mod no cliente ainda conseguem entrar e resgatar com `/resgatar <código>`.

## Para o jogador

- Tecla **K** (configurável em Controles), o botão com a estrela no inventário, ou `/resgatar` abrem a tela.
- `/resgatar <código>` resgata direto pelo chat.

## Administração (`/aredeem`, OP nível 3)

| Comando | O que faz |
|---|---|
| `/aredeem create <código> [usos\|-1] [7d\|12h\|30m\|never]` | Cria um código |
| `/aredeem addreward <código> <recompensa>` | Adiciona uma recompensa |
| `/aredeem delreward <código> <nº>` | Remove a recompensa pelo número |
| `/aredeem info <código>` | Mostra usos, validade e recompensas |
| `/aredeem list` | Lista todos os códigos |
| `/aredeem enable\|disable <código>` | Liga/desliga |
| `/aredeem setuses <código> <n\|-1>` | Muda o limite de usos |
| `/aredeem setexpire <código> <tempo\|never>` | Muda a validade |
| `/aredeem history <código>` | Últimos resgates (jogador, data, IP) |
| `/aredeem reset <código> <jogador>` | Deixa o jogador resgatar de novo |
| `/aredeem delete <código>` | Apaga o código |
| `/aredeem open <jogador>` | Abre a tela para um jogador |
| `/aredeem reload` | Recarrega a configuração |

### Formatos de recompensa

```
command:eco give {player} 5000           comando pelo console ({player} = nome do jogador)
player_command:spawn                      comando executado como o jogador
item:minecraft:diamond:0:5                item modid:nome[:meta[:quantidade]] (itens de mods funcionam)
item:minecraft:diamond_sword:0:1 {display:{Name:"Lâmina"}}   item com NBT
message:&aObrigado por jogar!             mensagem para o jogador
broadcast:&e{player} resgatou um código!  mensagem para todos
CONSOLE_COMMAND:...                       formato antigo do mRedeem, aceito como command:
```

Itens que não cabem no inventário caem no chão (o jogador é avisado). Se o jogador sair no meio do resgate, as recompensas ficam pendentes e são entregues no próximo login.

## O que mudou em relação ao mRedeem

| Problema no mRedeem | Como ficou |
|---|---|
| Contador de usos dentro do `config.yml` | Banco de dados; config só tem configuração |
| Escrita de YAML a cada resgate na thread principal | Banco numa thread dedicada |
| Spam no botão podia resgatar 2× ou passar do limite | Transação com `UNIQUE(code, player)` e `UPDATE ... WHERE uses < max_uses`, uma fila só |
| Sem limite de tentativas | Bloqueio após N erros + intervalo mínimo entre tentativas |
| Item sumia com inventário cheio | Sobra cai no chão |
| Licença com chamada HTTP para fora | Nada sai do servidor |
| Tela presa ao CustomNPC+ (256px, fonte do Minecraft) | Motor de UI próprio |

## Configuração (`config/akashicredeemcode.cfg`)

- `database`: `type` (`sqlite`/`mysql`), arquivo SQLite, dados do MySQL e prefixo das tabelas. Use MySQL para compartilhar códigos entre servidores.
- `ratelimit`: `maxFailures`, `failureWindowSeconds`, `cooldownSeconds`, `requestIntervalMillis`.
- `messages`: todas as mensagens, com `&` para cores.

Cliente: `config/akashicredeemcode-client.cfg`

- `client.inventoryButton`: mostra o botão no inventário.
- `efeitos.qualidade`: `ALTO` (shaders, partículas completas), `MEDIO`, `BAIXO` ou `DESLIGADO`.
- `efeitos.reduzirMovimento`: corta tremidas, onda de choque e flashes.
- `sons.volume`: 0.0 a 1.0, multiplica todos os sons da tela.
- `sons.ambiente`: liga/desliga o loop ambiente enquanto a tela está aberta.

## Efeitos e sons

- Camadas: UI base com entrada em cascata, onda de choque (shader GLSL com fallback), luzes aditivas (lanterna, estrela do brasão, moldura, brilho do título) e partículas em pool (brasas, poeira, carga em espiral, explosão de sucesso, chuva dourada, estilhaços de erro).
- 26 SFX em `assets/akashicredeemcode/sounds/ui/` (gerados com ElevenLabs, normalizados), com variações sem repetição, loop de carga com pitch subindo e ambiente em stream.
- O resultado do servidor espera pelo menos 350 ms de antecipação antes de tocar o sucesso ou o erro.

## Desenvolvimento

Requer JDK 8 e JDK 17 instalados (o toolchain do RetroFuturaGradle usa os dois).

```bash
gradle build                     # jar em build/libs/
gradle test                      # testes do banco e do limite de tentativas
gradle runClient -Ppreview=idle -PpreviewSize=1600x900   # abre a tela sem servidor
```

`-Ppreview` aceita `idle`, `typing`, `loading`, `success`, `error` e `demo` (roteiro completo animado: digitação, sucesso, erro e fechamento).

### Estrutura

```
com.akashic.redeemcode
├── AkashicRedeemCode        @Mod, ciclo de vida
├── common                   protocolo (canal AkashicRedeem), formato de código, status
├── server                   RedeemServer, RedeemService, RateLimiter, config
│   ├── storage              SqlRedeemRepository (SQLite/MySQL)
│   ├── reward               RewardExecutor
│   └── command              /resgatar e /aredeem
└── client                   ClientProxy, tecla, botão no inventário
    ├── ui                   HdTexture, TtfFont, UiDraw, UiAssets (motor de UI)
    └── screen               GuiRedeemCode
```

As fontes Noto estão sob a SIL Open Font License 1.1 (`assets/akashicredeemcode/fonts/OFL-Noto.txt`).
