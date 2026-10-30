# TCG Online APK

Projeto Android para usar a colecao com base inicial local e imagens remotas.

## Objetivo

- manter app Flask para PC e futura hospedagem
- manter o app Android no mesmo repositorio
- usar Room e offline_seed.json como base inicial local
- carregar imagens por URL remota

## Estrutura

- app/src/main/assets/offline_seed.json: base inicial de colecoes/cartas

## Telas do app (Jetpack Compose)

- **Launcher** (`ui/LauncherScreen.kt`): tela inicial com acesso a Pastas, Cartas das colecoes e Gerenciar cartas.
- **Pastas** (`ui/FoldersScreen.kt`): escolhe uma pasta, filtra cartas por nome/passcode e permite ampliar e navegar pelas cartas filtradas.
- **Cartas das colecoes** (`ui/MainScreen.kt`): escolhe a colecao, busca por nome/passcode e controla quantidades.
- **Gerenciar cartas** (`ui/ManageCardsScreen.kt`): busca global por nome/passcode e lista paginada de 50 cartas.
- **Colecoes** (`ui/CollectionsScreen.kt`): lista plana (sem agrupar por pasta) com busca por nome/pasta.
  Cada item mostra nome, pasta (`folderName`) e série, cartas cadastradas (`cardCount`), total declarado
  (`totalCards`), possuídas (`ownedCount`), cópias (`totalQuantity`) e % completo com barra de progresso.
  Dados vêm de `SeedRepository.observeCollectionSummaries(query)` (Room, `CollectionSummary`).
  - Acesso: botão **Coleções** na barra superior da tela de Cartas.
  - Tocar numa coleção a seleciona e volta à tela de Cartas já filtrada por ela; o botão Voltar do sistema retorna sem alterar a seleção.
  - Textos em `res/values/strings.xml` (prefixo `collections_`).
  - **Imagem da coleção**: cada card mostra uma miniatura (80dp, cantos arredondados) à direita das 3 primeiras linhas (nome, pasta/série, descrição).
    - Pasta: `app/src/main/assets/collection_bkg/`
    - Nome do arquivo = nome da coleção (campo `name`, ex.: `AST` -> `ast.jpg`), sem diferenciar maiúsculas/minúsculas (`AST.JPG` também funciona).
    - Formatos aceitos: `.jpg`, `.jpeg`, `.png`, `.webp`. Outros arquivos (ex.: `.gitkeep`) são ignorados.
    - Descoberta dinâmica: o app lista a pasta em tempo de execução (`context.assets.list`), então basta adicionar os arquivos e gerar a build; não há lista fixa no código.
    - Recomendação: ~300px de largura, JPEG qualidade ~80 (cada arquivo fica em ~15-40 KB) para manter o APK leve. Imagens maiores funcionam, mas só aumentam o APK.
    - Coleção sem imagem usa o placeholder `yugioh_bg`, mantendo o layout uniforme.

## Navegacao e busca

- O launcher abre as telas **Pastas**, **Cartas das colecoes** e **Gerenciar cartas**.
- Pastas e cartas da colecao permitem buscar cartas pelo nome ou passcode; ao ampliar uma carta, deslize a imagem horizontalmente para navegar na lista filtrada.
- Gerenciar cartas busca em todas as colecoes e mostra 50 cartas por pagina, com navegacao anterior/proxima.

## Passo a passo

1. Atualize a base Flask normalmente.
2. Exporte a seed compartilhada:
   - `python outros/export_offline_seed.py`
3. Copie ou atualize `android-offline/app/src/main/assets/offline_seed.json`.
4. Abra a pasta `android-offline` no Android Studio.
5. Aguarde Gradle Sync.
6. Gere o APK debug:
   - Build > Build Bundle(s) / APK(s) > Build APK(s)

```bash
cd android-offline
gradlew.bat :app:assembleDebug
```

## Build independente (sem misturar com Flask)

O modulo Android possui build separada e nao depende da build Flask.

Arquivos de build proprios:
- `android-offline/gradlew`
- `android-offline/gradlew.bat`
- `android-offline/gradle/wrapper/*`

Antes de compilar, configure o SDK Android:

1. Copie `local.properties.example` para `local.properties`
2. Ajuste `sdk.dir` para a pasta do seu Android SDK

Comando de build por terminal:

```bash
cd android-offline
gradlew.bat :app:assembleDebug
```

## Versionamento das builds

Versao atual configurada:
- VERSION_NAME=0.0.4
- VERSION_CODE=4

Arquivo de controle:
- `android-offline/version.properties`

Para subir a proxima build (patch):

```bash
python outros/android_version_bump.py
```

Depois gere o APK normalmente:

```bash
cd android-offline
gradlew.bat :app:assembleDebug
```

## Observacoes

- O app Android usa Room/SQLite local para a base inicial.
- As imagens sao carregadas por URL remota usando o numero da carta.
- Se faltar imagem, o app mostra placeholder.
- O backend Android e local (Room/SQLite), separado do Flask.
