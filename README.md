# pKits

Sistema de kits com menu, preview e editor in-game para servidores Minecraft (Paper 1.21+).

> **AVISO:** Este plugin **nao e open source**. E um projeto **pago** e de uso privado. Nao e permitido copiar, distribuir, modificar ou republicar o codigo sem autorizacao expressa do autor.

Todos os direitos reservados.

---

## Indice

- [Sobre o projeto](#sobre-o-projeto)
- [Principais funcionalidades](#principais-funcionalidades)
- [Comandos](#comandos)
- [Permissoes](#permissoes)
- [Arquivos de configuracao](#arquivos-de-configuracao)
- [Como instalar](#como-instalar)
- [Como compilar](#como-compilar)
- [Dependencias](#dependencias)
- [Estrutura do codigo](#estrutura-do-codigo)

---

## Sobre o projeto

O **pKits** é um sistema de kits para servidores Minecraft com menu interativo, visualização prévia dos itens (preview) e editor in-game completo. Permite criar, editar, excluir e resgatar kits com cooldown personalizado, permissão por kit, entrega opcional em Shulker Box e muito mais.

Desenvolvido em Java com a API PaperMC 1.21.11.

---

## Principais funcionalidades

### Menu de kits
Menu paginado com visualização dos kits disponíveis, cooldown restante, permissão necessária, quantidade de itens e status (disponível, sem permissão, em cooldown, já resgatado).

### Preview de itens
Clique direito em um kit para visualizar os itens que ele entrega antes de resgatar.

### Editor in-game
Crie kits colocando itens no inventário e fechando o menu para salvar. Edite nome, descrição (lore), ícone, cooldown, permissão, posição no menu, brilho no ícone, auto-equipar armadura e entrega em Shulker Box.

### Cooldown personalizado
Cada kit pode ter seu próprio cooldown (ex.: 7d, 12h30m, 90 segundos, 0 para sem cooldown, -1 para uso único).

### Entrega em Shulker Box
Os kits podem ser entregues dentro de uma Shulker Box com nome e lore personalizados.

### Auto-equipar armadura
Opcionalmente, a armadura do kit pode ser equipada automaticamente ao resgatar.

### Importação do PlayerKits
Importa os cooldowns antigos do PlayerKits / PlayerKits2 automaticamente na inicialização ou via comando `/kit importar`.

### Caractere de textura (Resource Pack)
Cada kit pode ter um caractere de textura personalizado que aparece antes do nome no menu (ex: ★, ◆, ♦). O jogador precisa ter o resource pack do servidor instalado para que o caractere seja renderizado com a textura personalizada. Configure a URL do resource pack em `config.yml > resource-pack`.

---

## Comandos

| Comando | Descricao | Permissao |
|---------|-----------|-----------|
| `/kits` | Abre o menu de kits | `pkits.use` |
| `/kit [nome]` | Resgata um kit | `pkits.use` |
| `/kit criar [nome]` | Cria um novo kit | `pkits.admin` |
| `/kit editar [nome]` | Edita um kit existente | `pkits.admin` |
| `/kit deletar [nome]` | Remove um kit | `pkits.admin` |
| `/kit reload` | Recarrega os arquivos | `pkits.admin` |
| `/kit importar` | Importa cooldowns do PlayerKits | `pkits.admin` |
| `/kit valor [texto]` | Responde a um pedido de texto do editor | `pkits.admin` |

Alias: `/kit` também pode ser usado como `/pkit`.

---

## Permissoes

| Permissao | Default | Descricao |
|-----------|---------|-----------|
| pkits.use | true | Usar o comando `/kits` e resgatar kits |
| pkits.admin | op | Acesso total a todos os comandos de admin |
| pkits.bypass.cooldown | op | Ignora cooldown de kits |
| pkits.bypass.permission | op | Ignora permissao necessaria de kits |

---

## Arquivos de configuracao

| Arquivo | Descricao |
|---------|-----------|
| config.yml | Configuracoes principais (formato de tempo, sons, shulker, layout, menu, editor, migracao) |
| messages.yml | Todas as mensagens do plugin com suporte a MiniMessage e gradientes |

### Exemplo de config.yml:

```yaml
time-format:
  days: "d"
  hours: "h"
  minutes: "m"
  seconds: "s"

sounds:
  success: "entity.player.levelup"
  error: "entity.villager.no"
  click: "ui.button.click"

shulker:
  material: PURPLE_SHULKER_BOX
  name: "<gradient:#a18cd1:#fbc2eb><bold>Kit</bold></gradient> %kit-name% <dark_gray>(%index%/%boxes%)"

layout:
  armor-slots:
    helmet: 1
    chestplate: 2
    leggings: 3
    boots: 4

menu:
  title: "<gradient:#f6d365:#fda085><bold>Kits</bold></gradient> <dark_gray>(%page%/%pages%)"
  rows: 6

# Importacao de cooldowns do PlayerKits / PlayerKits2
migration:
  import-on-start: true
  sources:
    - PlayerKits
    - PlayerKits2

# URL do resource pack do servidor (opcional)
# Os jogadores precisam aceitar o resource pack para ver
# as texturas dos caracteres nos nomes dos kits.
resource-pack:
  url: ""
  hash: ""
```

---

## Como instalar

1. Baixe o JAR do plugin.
2. Coloque o arquivo `pKits-1.0.0.jar` na pasta `plugins/` do seu servidor.
3. Reinicie o servidor.
4. Configure o `config.yml` conforme necessário.
5. Use `/kit reload` para aplicar alterações sem reiniciar.

---

## Como compilar

### Pré-requisitos
- Java 21+
- Maven

### Comando de build:

```bash
mvn -q -DskipTests clean package
```

O JAR será gerado em: `target/pKits.jar`

---

## Dependencias

### Obrigatorias
- Java 21+
- PaperMC API 1.21.11

---

## Estrutura do codigo

```
src/main/java/pkits/
├── PKitsPlugin.java              # Classe principal do plugin
├── commands/
│   ├── KitCommand.java           # Comando /kit (gerenciamento)
│   └── KitsCommand.java          # Comando /kits (menu)
├── guis/
│   ├── MainMenu.java             # Menu principal de kits
│   ├── PreviewMenu.java          # Preview de itens do kit
│   ├── EditorMenu.java           # Editor in-game
│   ├── ItemsMenu.java            # Edicao de itens recebidos
│   ├── KitItems.java             # Utilitario de itens do kit
│   ├── KitLayout.java            # Layout dos menus
│   └── MenuHolder.java           # Holder dos inventarios GUI
├── listeners/
│   ├── MenuListener.java         # Cliques nos menus
│   └── ChatInputListener.java    # Entrada de texto no chat (editor)
├── managers/
│   ├── KitManager.java           # Gerenciamento de kits
│   ├── CooldownManager.java      # Controle de cooldowns
│   ├── InputManager.java         # Gerenciamento de entrada de texto
│   ├── MessageManager.java       # Mensagens do plugin
│   └── PlayerKitsImporter.java   # Importacao do PlayerKits
├── models/
│   ├── Kit.java                  # Modelo de dados de um kit
│   ├── ClaimStatus.java          # Status de resgate
│   └── InputType.java            # Tipo de entrada do editor
└── utils/
    ├── ArmorUtil.java            # Utilitario de armadura
    ├── ItemFactory.java          # Fabrica de itens
    ├── ItemSerializer.java       # Serializacao de itens
    ├── Placeholders.java         # Placeholders de mensagens
    ├── Slots.java                # Slots dos menus
    ├── SoundUtil.java            # Sons da interface
    ├── Text.java                 # Utilitario de texto
    └── TimeFormat.java           # Formatacao de tempo
```

---

## Licenca e uso

Este plugin e pago e de uso privado. Nao e permitido copiar, distribuir, modificar ou republicar o codigo sem autorizacao expressa do autor.

Todos os direitos reservados.
