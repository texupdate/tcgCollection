# Local Seed

Arquivos desta pasta servem como camada compartilhada de dados entre:
- app Flask no PC
- app Android (APK)

## Formato principal

Arquivo esperado: `offline_seed.json`

Campos:
- collections[]: dados das colecoes
- cards[]: dados das cartas
- image_path: URL ou caminho de imagem exportado para a base inicial
- pokemon_sets[] e pokemon_cards[]: catálogo separado (opcionais em seeds antigas).
  Os IDs são strings TCGdex; veja `README_POKEMON.md` na raiz.

## Fluxo sugerido

1. Atualizar o banco do Flask normalmente.
2. Executar `python outros/export_offline_seed.py` para gerar `offline_seed.json`
   apenas se o banco contiver também os dados Yu-Gi-Oh corretos. Para atualizar
   só Pokémon preservando os arrays antigos, usar `--pokemon-only`.
3. Executar `python outros/sync_android_offline_assets.py` (valida o JSON e copia para `android-offline/app/src/main/assets/offline_seed.json`).
4. Gerar o APK Android pelo Android Studio.

## Atualizacao em instalacoes existentes

O app guarda o SHA-256 da seed aplicada (SharedPreferences `seed_state`). Quando o asset muda,
a seed e mesclada na base Room existente sem apagar linhas, em uma transacao para ambos os jogos.
Para IDs Yu-Gi-Oh existentes preserva `description`, `folder_name` e `notes` da colecao e
`quantity`, `tipo_origem`, `language`, `condition`, `notes`, `purchase_price` e `current_value`
da carta, inclusive valores nulos. Para IDs novos usa os valores da seed.
Nome, serie, totais e demais metadados de catalogo das colecoes/cartas existentes sao
atualizados pela seed. Cartas/colecoes removidas do desktop nao sao removidas do app.

Pokémon usa schema Room v3: a migração v1→v2 cria as tabelas e v2→v3 acrescenta
as colunas nullable de preços, sem apagar tabelas existentes. Em instalações
existentes o merge preserva quantidade, notas e preços Pokémon locais; nenhum
registro é removido. Para
atualizar apenas Pokémon sem substituir coleções antigas da seed, use
`python outros/export_offline_seed.py --pokemon-only` antes do sync.
Testes Room com Robolectric cobrem migrações simuladas, asset real e rollback;
a migração e o merge em aparelho ou emulador continuam necessitando validação própria.

Esta correcao evita novas sobrescritas, mas nao recupera valores ja perdidos antes de sua
instalacao. Mantenha backups e nao reutilize IDs para cartas ou colecoes diferentes:
o merge identifica registros por ID, sem historico para distinguir identidades alteradas.

## Observacoes

- O Android usa Room com esta seed como base inicial.
- As imagens são remotas; cartas Pokémon continuam visíveis quando a imagem falta.
- O Flask e o Android mantem bancos locais distintos.
- Seeds contêm quantidades de inventário e podem conter notas pessoais. Revise
  conteúdo e privacidade antes de compartilhar, publicar ou enviar arquivos de seed
  e backups; não presuma que sejam apenas dados de catálogo.
# Valores manuais e Room v3

`purchase_price` e `current_value` são valores unitários manuais BRL,
opcionais para os dois jogos; seed legada sem os campos equivale a null.
O merge Room preserva quantidade, notas e preços locais, inclusive null,
quando a carta já existe; para cartas novas, usa os valores da seed. O merge
atualiza metadados de catálogo (por exemplo nome e imagem) a partir da seed,
e mantém linhas locais ausentes nela. Não há sincronização com o Flask em
tempo real. Se um ID de carta existente apontar para outra coleção/set, o
merge inteiro é recusado. IDs numéricos de coleções de bancos independentes
não possuem identidade global; confira a origem antes de distribuir uma seed
de outro banco. A migração aditiva Room 1→2→3 ou 2→3 não apaga tabelas.

No pacote `data`, `SeedRepository.updateCardInventory` e
`updatePokemonValues` aplicam quantidade e preços atomicamente. `MoneyUpdate.Keep`
preserva o campo e `MoneyUpdate.Set(null)` o limpa; `Set("1,005")` arredonda
para 1,01. Os métodos `observeYugiohTotal`, `observeYugiohCollectionTotal`,
`observePokemonTotal` e `observePokemonSetTotal` retornam `ManualTotal` com
`totalValue: BigDecimal` e `unpricedQuantity`. As telas Compose exibem totais
gerais e por coleção/set, permitem editar preços e usam os métodos atômicos de
quantidade. Quantidade × valor atual conhecido compõe o total; preço de compra
não é somado e cópias sem valor atual são contadas separadamente. Notas Pokémon
continuam disponíveis no repositório/API, mas não são editáveis nas telas atuais.

Para botões de quantidade use `incrementCard`/`decrementCard` (Yu-Gi-Oh) e
`incrementPokemon`/`decrementPokemon` (Pokémon): cada operação é um UPDATE
atômico, limitado a 0 e 2147483647. O retorno Pokémon é o número de linhas
encontradas; observe a carta para obter a quantidade resultante. No limite
superior o incremento Room mantém o valor (a API web retorna 400).
`setPokemonNotes` atualiza apenas notas e não sobrescreve quantidade ou preços.
