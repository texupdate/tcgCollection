# Pokémon: catálogo e inventário independente

## Fonte e cobertura

Fonte pública: [TCGdex REST em inglês](https://tcgdex.dev/rest/set),
[listagem](https://api.tcgdex.net/v2/en/sets), com dados mantidos pela comunidade.
Os dados não são uma lista oficial completa; nomes estão em inglês. Filtra-se pela
data de lançamento informada em cada expansão entre 2014-01-01 e 2026-12-31,
inclusive expansões anunciadas com data futura. Sets sem data válida
são informados separadamente, pois não é possível determinar o ano. TCG Pocket
(série `tcgp`, produto digital) é excluído; não há garantia de cobertura de todas
as regiões, promoções, variantes, raridades ou imagens.

Na consulta realizada nesta implementação: 109 expansões, 13.844 cartas; por ano:
2014: 10, 2015: 8, 2016: 8, 2017: 9, 2018: 6, 2019: 9, 2020: 6,
2021: 9, 2022: 10, 2023: 11, 2024: 7, 2025: 9, 2026: 7.
Contagem declarada e cartas retornadas divergiram em `tk-sm-l` (30/18) e
`mfb` (48/34), respectivamente.
Os números podem mudar na fonte; o importador informa divergências e IDs sem data.
Imagens são URLs externas, não são armazenadas no APK e precisam de rede/cache.
Não há valores, variantes nem raridades inventados.

Dados TCGdex: Copyright (c) 2021 TCGdex, [licença do banco](https://github.com/tcgdex/cards-database/blob/master/LICENSE);
aviso incluído junto da seed e nos assets Android (`TCGDEX_LICENSE.txt`).
Imagens/marcas Pokémon pertencem aos respectivos titulares; verifique os direitos
aplicáveis antes de redistribuir. O projeto não baixa as imagens.

## Importação e seed

Faça backup do SQLite e das seeds antes de atualizar. Na raiz:

```powershell
python outros/import_pokemon.py --dry-run
python outros/import_pokemon.py
python outros/export_offline_seed.py --pokemon-only
python outros/sync_android_offline_assets.py
```

Opcionalmente, `--set xy1` limita a expansão (pode repetir); dados não retornados
não são apagados. Após baixar todas as respostas, o importador grava em uma
transação; falhas de rede interrompem antes de gravar. Reimportar atualiza
metadados e preserva `quantity` e `notes`. O SQLite padrão é
`instance/tcg_collection.db`; `TCG_DATABASE_URI` permite outro banco SQLite.

`--pokemon-only` preserva os arrays Yu-Gi-Oh existentes da seed, sendo adequado
quando o banco Flask só tem Pokémon. A exportação **sem** esse parâmetro substitui
também os arrays antigos pelos dados do banco Flask: use-a somente quando ele
contiver os dados Yu-Gi-Oh corretos. O sync valida e faz backup do asset anterior.
Depois gere o APK. Nenhum mecanismo sincroniza inventários entre dispositivos ou
de volta ao Flask: cada instalação mantém quantidades e notas próprias.
Ao aplicar a seed no Android, o merge preserva os campos de inventário e notas
locais dos IDs existentes, mas atualiza metadados de catálogo. Valores perdidos
antes desta correção não são recuperados; IDs reutilizados podem associar dados
locais a outro item. Faça backup antes de atualizar uma instalação existente.
Veja os campos preservados em [shared/offline_seed/README.md](shared/offline_seed/README.md).

## Integração Android

Pacote real: `com.texupdate.tcgcollection.data`. O schema Room atual é v3:
v1→v2 cria as tabelas Pokémon; v2→v3 acrescenta as colunas nullable de preços,
sem apagar tabelas existentes. `SeedRepository.observePokemonSummaries(year: Int? = null)`
retorna `Flow<List<PokemonSetSummary>>` com `id`, `name`, `releaseDate`,
`totalCards` (fonte), `cardsCount` (importadas), `ownedCards` (distintas).
Para UI, o ano é `releaseDate.take(4).toInt()`.
`observePokemonSets()`, `observePokemonSets(year)`, `observePokemonCards(setId)`,
`observePokemonCard(id)`, `updatePokemonInventory(id, quantity, notes)`,
`incrementPokemon`/`decrementPokemon`, `updatePokemonValues` e os fluxos de
totais agregados também estão disponíveis. Na mudança da seed, o merge é
transacional e preserva quantidade, notas e preços locais; não remove registros
antigos. Seeds antigas sem as duas listas Pokémon continuam válidas.

Testes Room com Robolectric cobrem migrações simuladas v1→v2 e v2→v3, o asset
real e rollback do merge; há também testes unitários de validação de valores.
Não houve validação em emulador ou dispositivo.

## Interfaces

Web e Android iniciam com a escolha entre Yu-Gi-Oh! e Pokémon. Em Pokémon,
permitem escolher o ano (2014–2026, inicialmente 2026), abrir uma expansão,
buscar e consultar cartas. A tela de gerenciamento mostra quantidades, valores
unitários manuais e o total conhecido; no detalhe da carta, os controles `+`/`−`
alteram a quantidade e o diálogo permite editar preço de compra e valor atual
por unidade. No web, o detalhe também permite navegar pelas cartas com setas ou
deslize; no Android há navegação por botões e deslize. Valores unitários são
compartilhados por todas as cópias da linha. O total usa quantidade × valor
atual conhecido, não inclui preço de compra e informa à parte as cópias sem
valor atual. Notas continuam editáveis pela API/repositório, não por essas telas.

A contagem exibida para a expansão é a declarada pela fonte, que pode diferir
do número de cartas importadas. As telas tratam carregamento, catálogo vazio e
erro; imagens ausentes ou inacessíveis não impedem a exibição dos dados.

O contrato HTTP completo está em `API_DOCS.md`. A interface web requer JavaScript;
as imagens remotas dependem de rede ou cache. Os testes automatizados não
substituem validação em emulador ou dispositivo físico.
