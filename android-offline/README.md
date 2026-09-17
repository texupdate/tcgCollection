# TCG Offline APK

Projeto Android offline para usar a colecao sem internet.

## Objetivo

- manter app Flask para PC e futura hospedagem
- manter app Android offline no mesmo repositorio
- usar dados e imagens embutidos no APK

## Estrutura

- app/src/main/assets/offline_seed.json: base inicial de colecoes/cartas
- app/src/offline/assets/cards/: imagens locais das cartas (somente flavor offline)

## Flavors de build

- `offline`: usa imagens embutidas no APK
- `online`: usa imagens por URL (app bem menor)

## Passo a passo

1. Atualize a base Flask normalmente.
2. Exporte seed compartilhada:
   - `python outros/export_offline_seed.py`
3. Sincronize assets Android:
   - `python outros/sync_android_offline_assets.py`
4. Abra a pasta `android-offline` no Android Studio.
5. Aguarde Gradle Sync.
6. Gere APK:
   - Build > Build Bundle(s) / APK(s) > Build APK(s)

Comandos por flavor:

```bash
cd android-offline
gradlew.bat :app:assembleOfflineDebug
gradlew.bat :app:assembleOnlineDebug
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

Versao inicial configurada:
- VERSION_NAME=0.0.1
- VERSION_CODE=1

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

- O app Android nao depende de API para imagens quando `image_path` aponta para `cards/<arquivo>`.
- Se faltar imagem, o app mostra placeholder.
- O backend Android e local (Room/SQLite), separado do Flask.
