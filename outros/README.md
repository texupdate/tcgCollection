# Scripts Auxiliares

Esta pasta contém scripts utilitários e de desenvolvimento que não fazem parte do core da aplicação principal.

## 🔧 Scripts de Manutenção

### Verificação (check_*.py)
- `check_all_as_cards.py` - Verifica todas as cartas AS
- `check_card.py` - Verifica uma carta específica
- `check_mfc_cards.py` - Verifica cartas MFC
- `check_raigeki.py` - Verifica carta Raigeki

### Limpeza (clear_*.py)
- `clear_database.py` - Limpa o banco de dados
- `clear_via_api.py` - Limpa via API

### Debug (debug_*.py)
- `debug_mfc.py` - Debug de cartas MFC
- `debug_render.py` - Debug de renderização

## 🖼️ Scripts de Imagens

### Fetch de Imagens (fetch_*.py)
- `fetch_card_images.py` - Busca imagens de cartas
- `fetch_images_api.py` - Busca imagens via API

### Correção de Imagens (fix_*.py)
- `fix_all_as_cards.py` - Corrige todas as cartas AS
- `fix_card_image.py` - Corrige imagem de uma carta
- `fix_card_images.py` - Corrige múltiplas imagens
- `fix_remaining_cards.py` - Corrige cartas restantes
- `fix_total_cards.py` - Corrige total de cartas

### Restauração
- `restore_orica_images.py` - Restaura imagens Orica

## 📥 Scripts de Importação

- `import_cards.py` - Importação de cartas via CSV
- `import_pokemon.py` - Importação do catálogo TCGdex; veja [README_POKEMON.md](../README_POKEMON.md).

## 🎨 Scripts de Orica

- `mark_as_orica.py` - Marca cartas como Orica

## 🔄 Scripts de Migração (migrate_*.py)

- `migrate_add_notes.py` - Adiciona campo de notas
- `migrate_add_orica.py` - Adiciona suporte Orica
- `migrate_add_serie.py` - Adiciona campo série
- `migrate_tipoOrigem.py` - Adiciona tipo de origem

## 🧪 Scripts de Teste (test_*.py, test_*.js)

- `test_api_raigeki.py` - Testa API Raigeki
- `test_mfc_pagination.js` - Testa paginação MFC
- `test_pagination.js` - Testa paginação
- `test_pagination_logic.py` - Testa lógica de paginação
- `test_pokemon.py` - Testes isolados da API, importação, seed e SQL da migração Pokémon.

## 🚀 Utilitários

- `abrir_app.bat` - Atalho para iniciar a aplicação (Windows)
- `book_temp.js` - Arquivo temporário do sistema de livro

## ℹ️ Nota

Estes scripts são ferramentas de desenvolvimento e manutenção. A aplicação principal funciona sem eles através do `app.py` na raiz do projeto.
# Recuperação Yu-Gi-Oh e proteção da seed

Se as coleções sumirem, confira a origem antes de restaurar. O Flask usa
`instance/tcg_collection.db` (ou `TCG_DATABASE_URI`), enquanto o Android usa
sua própria base Room e o asset. Não execute scripts destrutivos.

`python outros/restore_yugioh_seed.py` faz uma simulação somente leitura.
Após revisar a origem da seed e parar o Flask e outros escritores, execute
`python outros/restore_yugioh_seed.py --apply` para importar explicitamente.
Aceita `--database` e `--seed`; opera apenas se **ambas** as tabelas Yu-Gi-Oh
estiverem vazias. Recusa colisões na seed e banco parcialmente preenchido,
trava escritores, cria backup SQLite consistente na pasta do banco e insere
numa transação, sem modificar Pokémon. Para desfazer, pare os processos e
restaure o backup após preservar alterações posteriores. A seed não guarda
timestamps ou histórico de alterações; datas ausentes são gravadas como NULL.
Inventário ausente da seed não pode ser reconstruído automaticamente.

Para exigir a mesma fonte e contagens usadas na recuperação local, acrescente
`--require-versioned-yugioh --expect-collections 63 --expect-cards 4140`.
Antes de inserir, o script verifica `integrity_check` e chaves estrangeiras do
backup, obtém bloqueio exclusivo, compara o banco inteiro com o backup e
recusa alterações ou leitores concorrentes. No Windows, também consulta
handles de outros processos. Por segurança, recusa journal mode diferente de
`DELETE` e bancos Yu-Gi-Oh parcialmente preenchidos. As demais tabelas são
comparadas com o backup antes do commit.

O exportador agora recusa remover registros ou substituir dados pessoais
diferentes da seed existente. Se a alteração for intencional e revisada,
`python outros/export_offline_seed.py --allow-personal-overwrite` autoriza a
substituição; é criado backup da seed anterior. `--pokemon-only` preserva
Yu-Gi-Oh e também protege Pokémon existente. Nenhum destes comandos deve ser
executado automaticamente em dados reais sem revisão.

A primeira inicialização Flask de um SQLite com `pokemon_cards` anterior aos
preços cria backup `tcg_pre_money_*.db` ao lado do banco antes de acrescentar
as duas colunas nullable. Para rollback, pare os processos e restaure o backup,
observando que isso também reverte alterações posteriores.
