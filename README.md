# AkashicRedeemCode

Sistema de resgate de códigos para **Crucible 1.7.10** com interface própria, feito do zero para substituir o mRedeem.

São dois jars:

- **Plugin Bukkit (servidor Crucible):** `AkashicRedeemCode-Plugin-<versão>.jar`. Códigos em banco (SQLite ou MySQL), resgate atômico, limite de tentativas, histórico, recompensas pendentes e comandos de administração.
- **Mod Forge (cliente):** `AkashicRedeemCode-<versão>.jar`. Tela "Resgatar código" com texturas em alta resolução, fonte TrueType, efeitos e sons. Não depende do CustomNPC+.

Os dois conversam pelo canal de plugin messaging `AkashicRedeem`.

![Tela de resgate](docs/screens/tela-idle.png)

| Digitando | Carregando | Sucesso | Erro |
|---|---|---|---|
| ![](docs/screens/tela-typing.png) | ![](docs/screens/tela-loading.png) | ![](docs/screens/tela-success.png) | ![](docs/screens/tela-error.png) |

## Instalação

1. **Servidor:** coloque `AkashicRedeemCode-Plugin-<versão>.jar` em `plugins/`. O mod **não** vai no servidor.
2. **Cliente:** coloque `AkashicRedeemCode-<versão>.jar` em `mods/`.
3. Inicie o servidor uma vez para gerar `plugins/AkashicRedeemCode/config.yml`.
4. Por padrão o banco é SQLite (`plugins/AkashicRedeemCode/codigos.db`). O Crucible já traz os drivers do SQLite e do MySQL.

Jogadores sem o mod no cliente ainda conseguem entrar e resgatar com `/resgatar <código>`. Num servidor sem o plugin, o botão do inventário some e a tecla avisa que o servidor não tem o sistema.

## Para o jogador

- Tecla **K** (configurável em Controles), o botão com a estrela no inventário, ou `/resgatar` abrem a tela.
- `/resgatar <código>` resgata direto pelo chat.

## Administração (`/aredeem`)

Permissões: `akashicredeemcode.use` (todos) e `akashicredeemcode.admin` (OP por padrão).

`/aredeem` também responde por `/akashicredeem`.

| Comando | O que faz |
|---|---|
| `/aredeem criar <código> [usos\|-1] [7d\|12h\|30m\|nunca]` | Cria um código |
| `/aredeem addrecompensa <código> <recompensa>` | Adiciona uma recompensa |
| `/aredeem delrecompensa <código> <nº>` | Remove a recompensa pelo número |
| `/aredeem info <código>` | Mostra usos, validade e recompensas |
| `/aredeem listar` | Lista todos os códigos |
| `/aredeem ativar\|desativar <código>` | Liga/desliga |
| `/aredeem usos <código> <n\|-1>` | Muda o limite de usos |
| `/aredeem validade <código> <tempo\|nunca>` | Muda a validade |
| `/aredeem historico <código>` | Últimos resgates (jogador, data, IP) |
| `/aredeem resetar <código> <jogador>` | Deixa o jogador resgatar de novo |
| `/aredeem apagar <código>` | Apaga o código |
| `/aredeem abrir <jogador>` | Abre a tela para um jogador |
| `/aredeem mundos <código> <grupo:nome\|mundo:nome ...\|limpar>` | Whitelist de mundos do código |
| `/aredeem grupos` | Lista os grupos de mundo e mostra em qual você está |
| `/aredeem recarregar` | Recarrega a configuração |

### Whitelist de mundos

Um código pode valer só em certos mundos ou grupos de mundo:

```
/aredeem mundos NATAL grupo:skyblock            só nos mundos do grupo skyblock
/aredeem mundos NATAL grupo:skyblock mundo:spawn  skyblock ou o mundo spawn
/aredeem mundos NATAL limpar                    volta a valer em qualquer mundo
```

Os grupos vêm de `gruposDeMundo` no `config.yml`. Fora dos mundos permitidos o jogador recebe a mensagem `mundoErrado`, nenhum uso é gasto e a tentativa não conta para o bloqueio.

### Formatos de recompensa

```
command:eco give {player} 5000           comando pelo console ({player} = nome do jogador)
player_command:spawn                      comando executado como o jogador
item:minecraft:diamond:0:5                item modid:nome[:meta[:quantidade]] (itens de mods funcionam)
item:minecraft:diamond_sword:0:1 {display:{Name:"Lâmina"}}   item com NBT (entregue via minecraft:give)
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

## Configuração do plugin (`plugins/AkashicRedeemCode/config.yml`)

- `banco`: `tipo` (`sqlite`/`mysql`), arquivo SQLite, dados do MySQL e prefixo das tabelas. Use MySQL para compartilhar códigos entre servidores.
- `limite`: `errosMaximos`, `janelaErrosSegundos`, `bloqueioSegundos`, `intervaloMinimoMs`.
- `mensagens`: todas as mensagens, com `&` para cores.

`/aredeem recarregar` relê o arquivo.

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
gradle build                     # mod em build/libs/, plugin em plugin/build/libs/
gradle :plugin:test              # testes do banco, do limite de tentativas e do protocolo
gradle runClient -Ppreview=idle -PpreviewSize=1600x900   # abre a tela sem servidor
```

`-Ppreview` aceita `idle`, `typing`, `loading`, `success`, `error` e `demo` (roteiro completo animado: digitação, sucesso, erro e fechamento).

O plugin compila contra `plugin/libs/bukkit-api-1.7.10-crucible.jar`, gerado do código-fonte do Crucible por `tools/build-bukkit-api.sh` (só para compilar; em produção as classes vêm do servidor).

### Estrutura

```
common/   com.akashic.redeemcode.common     Java puro, usado pelos dois lados
          RedeemProtocol (canal AkashicRedeem), CodeFormat, RedeemStatus
plugin/   com.akashic.redeemcode.server     plugin Bukkit
          AkashicRedeemPlugin, ClientBridge (plugin messaging), RedeemService, RateLimiter, RedeemConfig
          storage/ SqlRedeemRepository · reward/ RewardExecutor · command/ /resgatar e /aredeem
src/      com.akashic.redeemcode            mod Forge (cliente)
          client/ ClientProxy, ClientNetwork, botão no inventário
          client/ui motor de UI · client/fx efeitos · client/audio sons · client/screen GuiRedeemCode
```

### Protocolo

| Mensagem | Direção | Conteúdo |
|---|---|---|
| `HELLO` | cliente → servidor | versão; enviado ao entrar no mundo |
| `WELCOME` | servidor → cliente | versão; libera a tela |
| `OPEN` | servidor → cliente | abre a tela (`/resgatar`, `/aredeem abrir`) |
| `REDEEM` | cliente → servidor | código |
| `RESULT` | servidor → cliente | status e mensagem formatada |

As fontes Noto estão sob a SIL Open Font License 1.1 (`assets/akashicredeemcode/fonts/OFL-Noto.txt`).
