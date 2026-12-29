# API Documentation - tcgCollection

## 📊 Endpoints da API

### Valores manuais e totais (ambos os jogos)

`purchase_price` e `current_value` são valores **unitários manuais em BRL**, não
cotações. Ambos aceitam número JSON ou texto numérico com ponto ou vírgula, de
0 a 999999999,99; `null` significa desconhecido (zero é um valor conhecido).
São arredondados a centavos com HALF_UP: `1,005` vira `1,01`. São rejeitados
negativos, booleanos, NaN/infinito, texto inválido e precisão/expoente extremos.
Quantidades são inteiros de 0 a 2147483647; o PUT Yu-Gi-Oh também aceita
strings apenas de dígitos, por compatibilidade. Dados não informados são
preservados; `null` limpa um preço. O conjunto do update é validado antes de
gravar e erros retornam 400.

* `PUT /api/cards/{id}` aceita atualização parcial de `quantity`,
  `purchase_price`, `current_value` e outros campos já existentes.
* `PATCH /api/pokemon/cards/{id}` aceita `quantity`, `notes`,
  `purchase_price`, `current_value` em qualquer combinação.
* `POST /api/cards/{id}/increment`, `POST /api/cards/{id}/decrement` e
  `POST /api/pokemon/cards/{id}/increment`, `/decrement` aplicam delta atômico
  no SQLite e retornam a carta completa; não exigem body. Decremento em zero
  permanece zero; incremento no máximo retorna 400; ID inexistente retorna
  404 JSON. Use essas operações para botões, nunca leitura seguida de escrita.
  Valores absolutos em PUT/PATCH continuam sujeitos a última gravação vence
  quando clientes editam a mesma quantidade simultaneamente.
* `GET /api/collections`, `/api/collections/{id}` e
  `/api/collections/by-name/{name}` incluem agregados Yu-Gi-Oh por coleção.
* `GET /api/stats` inclui agregados Yu-Gi-Oh; `GET /api/pokemon/stats`
  inclui os mesmos agregados Pokémon. `GET /api/pokemon/sets` inclui-os por set.

Os agregados são `total_value` (número JSON para clientes legados),
`total_value_exact` (texto decimal com duas casas, para não perder precisão em
valores grandes) e `unpriced_quantity` (cópias possuídas sem valor atual).
O total soma `quantity × current_value` conhecido, arredondando cada valor
unitário antes da multiplicação. Ausentes não viram preços zero: são excluídos
do total e contados em `unpriced_quantity`. Total zero com itens sem preço
portanto é um total parcial. Nenhum preço de compra é incluído no valor atual.

Exemplo: `PUT /api/cards/1` com `{"quantity":2,"current_value":"1,005"}`
retorna `current_value: 1.01`; sua contribuição é `2.02`. As representações
existentes de preços como REAL foram mantidas; agregados são calculados com
decimal, não com soma de ponto flutuante SQLite. O total exato em texto é a
referência para consumidores que precisam de precisão além de números JSON.
Uma linha de carta possui um único par de valores unitários aplicado a todas
as suas cópias; valores diferentes para cópias individuais da mesma linha não
são representados.

### Pokémon (independente de Yu-Gi-Oh!)

Dados persistidos em `pokemon_sets` e `pokemon_cards`. IDs são strings estáveis TCGdex,
não IDs numéricos de `/api/collections` ou `/api/cards`. Essas rotas antigas não mudam.

* `GET /api/pokemon/sets?year=2026`: array ordenado por `release_date,id`; `year`
  é opcional, inteiro de 2014 a 2026 (outro valor: 400). Cada item contém `id`,
  `name`, `release_date` (ISO), `series` e `logo_url` (ambos possivelmente nulos),
  `total_cards` (contagem declarada pela fonte), `cards_count` (cartas realmente
  importadas) e `owned_cards` (cartas distintas com `quantity > 0`).
* `GET /api/pokemon/sets/{id}/cards`: array ordenado por `position,id`, 404 se
  expansão desconhecida. Cada carta tem `id`, `set_id`, `local_id` (string, preserva
  zeros e letras), `name`, `image_url` (ou null), `position`, `quantity`, `notes`,
  `purchase_price` e `current_value` (valores unitários manuais em BRL ou `null`).
* `GET /api/pokemon/cards/{id}`: carta ou 404.
* `PATCH /api/pokemon/cards/{id}`: JSON com `quantity`, `notes`,
  `purchase_price` e/ou `current_value`, sem outros campos.
  `quantity` é inteiro de 0 a 2147483647; `notes` é texto de até 10000
  caracteres. Retorna carta completa (200), `{"message":"..."}` (400 ou 404).

As consultas não importam dados automaticamente. Veja `README_POKEMON.md` para
origem, cobertura, importação e contrato Room/seed.

### Cards (Cartas)

#### GET /api/cards
Retorna todas as cartas da coleção

**Response:**
```json
[
  {
    "id": 1,
    "name": "Carta Exemplo",
    "set_name": "Set Base",
    "card_number": "001",
    "rarity": "Rare",
    "card_type": "Monster",
    "quantity": 3,
    "condition": "Near Mint",
    "language": "Português",
    "notes": "Observações sobre a carta",
    "image_url": null,
    "purchase_price": 10.50,
    "current_value": 15.00,
    "created_at": "2026-05-09T12:00:00",
    "updated_at": "2026-05-09T12:00:00"
  }
]
```

#### GET /api/cards/{id}
Retorna uma carta específica

**Parâmetros:**
- `id` (int): ID da carta

#### POST /api/cards
Adiciona uma nova carta à coleção

**Body:**
```json
{
  "name": "Nome da Carta",
  "set_name": "Nome do Set",
  "card_number": "001",
  "rarity": "Rare",
  "card_type": "Monster",
  "quantity": 1,
  "condition": "Near Mint",
  "language": "Português",
  "notes": "Notas opcionais",
  "image_url": "url_da_imagem",
  "purchase_price": 10.50,
  "current_value": 15.00
}
```

#### PUT /api/cards/{id}
Atualiza uma carta existente

**Parâmetros:**
- `id` (int): ID da carta

**Body:** Mesmos campos do POST

#### PATCH /api/cards/{id}/passcode
Atualiza o passcode (id da carta Yu-Gi-Oh, armazenado em `card_number`) e recalcula `image_url`
para `https://images.ygoprodeck.com/images/cards/{passcode}.jpg`. Nao existe cache de imagem no
servidor; a URL nova invalida caches de navegador/app (indexados pela URL). Apos alterar, reexporte
a seed Android (`python outros/export_offline_seed.py`).

**Body:**
```json
{ "passcode": 46986414 }
```
`passcode`: inteiro ou string numerica (1 a 10 digitos, > 0). Zeros a esquerda sao removidos.

**Respostas:**
- `200` - carta atualizada (campos de `GET /api/cards/{id}` + `previous_passcode`, `previous_image_url`, `image_url_changed`). Header `Cache-Control: no-store`.
- `400` - `{"message": "..."}` payload invalido / passcode ausente, nao numerico, <= 0 ou > 10 digitos.
- `404` - `{"message": "Carta nao encontrada"}`.
- `409` - outra carta da **mesma colecao** ja usa o passcode: `{"message": "...", "conflict": {"id", "collection_number", "name"}}`. O mesmo passcode em colecoes diferentes e permitido.

**Uso na interface web:**
- Álbum (`/viewer`): ao ampliar uma carta, o campo "Pass Code" + botão "🔐 Alterar passcode" chama este endpoint (`static/book.js`).
- Gerenciar Cartas: botão "🔐 Pass" (`templates/manage_cards.html`). Passcode vazio no prompt continua removendo o passcode via `PUT /api/cards/{id}`.
- O cliente valida (apenas dígitos, 1-10, > 0), exibe `message` e, no 409, a carta em `conflict`. Após o 200, a imagem é recarregada com `?v=<timestamp>` (somente no cliente; o `image_url` salvo permanece sem o parâmetro).

#### PATCH /api/cards/{id}/name
Atualiza somente o nome da carta. O valor recebe `trim`, nao pode ser vazio e tem no maximo 200
caracteres. `updated_at` e sempre atualizado. Apos alterar, reexporte a seed Android
(`python outros/export_offline_seed.py`) se o app offline precisar do novo nome.

**Body:**
```json
{ "name": "Dark Magician" }
```

**Respostas:**
- `200` - carta atualizada (campos de `GET /api/cards/{id}` + `previous_name`, `name_changed`). Header `Cache-Control: no-store`.
- `400` - `{"message": "..."}` payload invalido / `name` ausente, nao textual, vazio (ou so espacos) ou > 200 caracteres.
- `404` - `{"message": "Carta nao encontrada"}`.

**Uso na interface web:**
- Gerenciar Cartas: botao "📝 Nome" (`templates/manage_cards.html`) abre um prompt, valida no cliente, chama este endpoint, exibe sucesso/erro e recarrega a lista.

#### DELETE /api/cards/{id}
Remove uma carta da coleção

**Parâmetros:**
- `id` (int): ID da carta

**Response:**
```json
{
  "message": "Card deleted successfully"
}
```

### Stats (Estatísticas)

#### GET /api/stats
Retorna estatísticas da coleção

**Response:**
```json
{
  "total_cards": 150,
  "unique_cards": 50,
  "total_value": 1250.50,
  "total_value_exact": "1250.50",
  "unpriced_quantity": 3,
  "total_collections": 4
}
```

## 🗄️ Modelo de Dados

### Card (Carta)

| Campo | Tipo | Obrigatório | Descrição |
|-------|------|-------------|-----------|
| id | Integer | Auto | ID único da carta |
| name | String(200) | Sim | Nome da carta |
| set_name | String(100) | Não | Nome do set/expansão |
| card_number | String(50) | Não | Número da carta no set |
| rarity | String(50) | Não | Raridade (Common, Rare, etc) |
| card_type | String(50) | Não | Tipo da carta |
| quantity | Integer | Não | Quantidade (padrão: 0) |
| condition | String(50) | Não | Condição física da carta |
| language | String(50) | Não | Idioma (padrão: Português) |
| notes | Text | Não | Notas adicionais |
| image_url | String(500) | Não | URL da imagem da carta |
| purchase_price | Float | Não | Preço de compra manual por exemplar em BRL |
| current_value | Float | Não | Valor atual manual por exemplar em BRL |
| created_at | DateTime | Auto | Data de criação |
| updated_at | DateTime | Auto | Data da última atualização |

## 🎯 Próximas Funcionalidades Sugeridas

- [ ] Busca e filtros por nome, set, raridade
- [ ] Upload de imagens das cartas
- [ ] Importação/Exportação de coleção (CSV, JSON)
- [ ] Gráficos de estatísticas
- [ ] Integração com APIs de preços (TCGPlayer, etc)
- [ ] Sistema de autenticação
- [ ] Múltiplas coleções/decks
- [ ] Histórico de preços
- [ ] Wishlist (cartas desejadas)
- [ ] Trading system (registro de trocas)
