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

- **Escolha de jogo** (`ui/PokemonNavigationScreens.kt`): abre Yu-Gi-Oh! ou Pokémon.
- **Launcher Yu-Gi-Oh!** (`ui/LauncherScreen.kt`): acesso a Coleções, Cartas das coleções e Gerenciar cartas.
- **Pokémon** (`ui/PokemonRoutes.kt` e `ui/PokemonNavigationScreens.kt`): expansões por ano, gerenciamento/pesquisa de cartas e resumo de total conhecido. O detalhe da carta permite ajustar quantidade com `+`/`−`, navegar por botões ou deslize e editar valores manuais por unidade; notas não são editáveis nessas telas. Veja [README_POKEMON.md](../README_POKEMON.md).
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

- Após escolher Yu-Gi-Oh!, o launcher abre **Coleções**, **Cartas das coleções** e **Gerenciar cartas**; a escolha de jogo também mostra o total conhecido de cada jogo.
- Cartas da colecao permite buscar cartas pelo nome ou passcode.
- Gerenciar cartas busca em todas as colecoes e mostra 50 cartas por pagina, com navegacao anterior/proxima.
- Em Pokémon, a lista de cartas é paginada em grupos de 50; os totais usam quantidade × valor atual informado e mostram separadamente cópias sem valor atual. O preço de compra não entra no total.

## Passo a passo

1. Atualize a base Flask normalmente.
2. Exporte a seed compartilhada:
   - `python outros/export_offline_seed.py`
   - Use a exportação completa somente com os dados Yu-Gi-Oh corretos no banco; para atualizar só Pokémon, acrescente `--pokemon-only`.
3. Execute `python outros/sync_android_offline_assets.py`.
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
- As imagens são remotas e dependem de rede ou cache; cartas Pokémon continuam visíveis sem imagem.
- O backend Android e local (Room/SQLite), separado do Flask.
- Room está no schema v3: migrações v1→v2 e v2→v3 são aditivas. Testes Robolectric cobrem migrações simuladas, merge/rollback e preços; testes unitários também cobrem validação de valores. A implementação não foi validada em emulador ou dispositivo.
