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

## Administração (`/aredeem` ou `/akashicredeem`)

Permissões: `akashicredeemcode.use` (todos) e `akashicredeemcode.admin` (OP por padrão). Tudo é feito por comando, sem abrir arquivo; as respostas no chat têm botões clicáveis.

```
/aredeem criar SKYBLOCK2027 3d grupo 100     cria: expira em 3 dias, só no grupo do seu mundo, 100 usos
/aredeem codigos                             lista clicável
/aredeem codigo SKYBLOCK2027                 painel com atalhos
/aredeem codigo SKYBLOCK2027 add itens       abre um baú: coloque os itens e feche (NBT de mods preservado)
/aredeem codigo SKYBLOCK2027 add comando /eco give %player% 50000
/aredeem codigo SKYBLOCK2027 edit itens      baú com os itens atuais: clique num item para remover, coloque novos nos espaços vazios
```

Em `criar`, os argumentos depois do código são opcionais e podem vir em qualquer ordem:

- **tempo:** `30s`, `10m`, `12h`, `3d`, `2w` ou `nunca` (padrão).
- **mundo:** `aqui` (mundo atual), `grupo` (grupos do mundo atual), `todos` (padrão), `grupo:nome`, `mundo:nome` ou só o nome. Vários com vírgula.
- **usos:** número (1 ou mais) ou `ilimitado` (padrão).

Ações de `/aredeem codigo <CÓDIGO>`: `add itens|comando|mensagem|anuncio`, `edit itens`, `recompensas`, `remover <nº>`, `tempo`, `mundo`, `usos`, `ativar`, `desativar`, `historico`, `resetar <jogador>`, `apagar`.

Outros: `/aredeem grupos` (grupos de mundo e onde você está), `/aredeem abrir <jogador>`, `/aredeem recarregar`.

### Whitelist de mundos

Fora dos mundos permitidos o jogador recebe a mensagem `mundoErrado`, nenhum uso é gasto e a tentativa não conta para o bloqueio. Os grupos vêm de `gruposDeMundo` no `config.yml`.

### Formatos de recompensa

```
command:eco give %player% 5000           comando pelo console (%player% = nome do jogador)
itemstack:<base64>                        item salvo pelo baú (add itens), com NBT completo
player_command:spawn                      comando executado como o jogador
item:minecraft:diamond:0:5                item modid:nome[:meta[:quantidade]] (itens de mods funcionam)
item:minecraft:diamond_sword:0:1 {display:{Name:"Lâmina"}}   item com NBT (entregue via minecraft:give)
message:&aObrigado por jogar!             mensagem para o jogador
broadcast:&e{player} resgatou um código!  mensagem para todos
CONSOLE_COMMAND:...                       formato antigo do mRedeem, aceito como command:
```

Itens que não cabem no inventário caem no chão (o jogador é avisado). Se o jogador sair no meio do resgate, ou o servidor desligar entre a gravação no banco e a entrega, as recompensas ficam pendentes e são entregues no próximo login.

O baú de itens é sempre um molde: os itens que você coloca voltam para o seu inventário ao fechar e o código guarda cópias. No `edit itens`, clicar num item atual remove a recompensa sem entregá-lo a você.

Em servidor offline (pirata), recompensas `command:` e itens com NBT não são executados para jogadores cujo nome tenha caracteres fora de `A-Z a-z 0-9 _`, para que um nome como `@a` não vire seletor no console. O caso aparece no log.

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
- `client.questButton`: mostra o botão de missões (livro do BetterQuesting) centralizado embaixo do botão de resgate. Só aparece se o BetterQuesting estiver instalado, e volta para a última tela de missões aberta.
- `client.buttonX` / `client.buttonY` (padrão -20 / 2): posição da coluna de botões relativa ao canto superior esquerdo do inventário, igual ao `invbutton.cfg` antigo.
- `efeitos.qualidade`: `ALTO` (shaders, partículas completas), `MEDIO`, `BAIXO` ou `DESLIGADO`.
- `efeitos.reduzirMovimento`: corta tremidas, onda de choque e flashes.
- `sons.volume`: 0.0 a 1.0, multiplica todos os sons da tela.
- `sons.ambiente`: liga/desliga o loop ambiente enquanto a tela está aberta.
- `tela.tamanho` (padrão 0.58): tamanho do popup em relação à janela; 0.92 deixa quase em tela cheia. Em janelas pequenas ele cresce sozinho (mínimo de ~760 px de largura) para continuar legível.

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
