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

## Fluxo sugerido

1. Atualizar o banco do Flask normalmente.
2. Executar `python outros/export_offline_seed.py` para gerar `offline_seed.json`.
3. Executar `python outros/sync_android_offline_assets.py` (valida o JSON e copia para `android-offline/app/src/main/assets/offline_seed.json`).
4. Gerar o APK Android pelo Android Studio.

## Atualizacao em instalacoes existentes

O app guarda o SHA-256 da seed aplicada (SharedPreferences `seed_state`). Quando o asset muda,
a seed e mesclada na base Room existente sem apagar linhas: colecoes e cartas novas sao inseridas,
metadados sao atualizados e `quantity`/`tipo_origem` das cartas ja existentes sao preservados.
Nao e necessario incrementar a versao do Room (schema inalterado). Cartas/colecoes removidas
do desktop nao sao removidas do app.

## Observacoes

- O Android usa Room com esta seed como base inicial.
- As imagens sao carregadas por URL remota; se nao houver URL, o app exibira placeholder.
- O Flask e o Android mantem bancos locais distintos.
