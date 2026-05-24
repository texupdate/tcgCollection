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

## 🚀 Utilitários

- `abrir_app.bat` - Atalho para iniciar a aplicação (Windows)
- `book_temp.js` - Arquivo temporário do sistema de livro

## ℹ️ Nota

Estes scripts são ferramentas de desenvolvimento e manutenção. A aplicação principal funciona sem eles através do `app.py` na raiz do projeto.
