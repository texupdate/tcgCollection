# Offline Seed

Arquivos desta pasta servem como camada compartilhada de dados entre:
- app Flask no PC
- app Android offline (APK)

## Formato principal

Arquivo esperado: `offline_seed.json`

Campos:
- collections[]: dados das colecoes
- cards[]: dados das cartas
- image_path: caminho relativo para imagem local (ex: `cards/89631139.webp`)

## Fluxo sugerido

1. Atualizar o banco do Flask normalmente.
2. Executar `python outros/export_offline_seed.py` para gerar `offline_seed.json`.
3. Copiar `offline_seed.json` para `android-offline/app/src/main/assets/offline_seed.json`.
4. Copiar imagens para `android-offline/app/src/main/assets/cards/`.
5. Gerar APK pelo Android Studio.

## Observacoes

- O Android offline usa imagens locais via assets.
- Se `image_path` estiver vazio, o app exibira placeholder local.
- Este fluxo permite manter dois backends distintos no mesmo repositorio.
