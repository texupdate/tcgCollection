# TCG Collection Manager

Sistema de gerenciamento de coleção de cartas TCG (Trading Card Game) com visualização em formato de livro aberto.

## 📋 Descrição

Aplicação web localhost para gerenciar sua coleção de cartas TCG com visualização interativa em formato de livro, permitindo:
- 📚 Múltiplas coleções com numeração própria
- 📖 Visualização em formato de livro aberto (18 cartas por página)
- ➕➖ Controle de estoque com botões + e - 
- 🎨 Segmentação Original vs Orica (customizadas/proxies)
- 🖼️ Imagens das cartas via URL
- 📊 Efeito visual para cartas com quantidade zero
- 🔍 Busca e filtros
- 📈 Estatísticas da coleção

## ✨ Funcionalidades Principais

### Visualização de Livro
- Layout em formato de livro aberto
- Página esquerda: cartas 1-9
- Página direita: cartas 10-18
- Navegação entre páginas
- Transparência cinza para cartas com quantidade 0

### Gerenciamento
- Criar múltiplas coleções
- Cadastrar cartas com número específico por coleção
- Incrementar/decrementar quantidade diretamente no livro
- Editar e remover cartas e coleções
- **🎨 Filtros Original vs Orica** (veja [GUIA_ORICA_RAPIDO.md](GUIA_ORICA_RAPIDO.md))
- **📥 Importação em massa via CSV** (veja [README_IMPORT.md](README_IMPORT.md))
- **🖼️ Busca automática de imagens Yu-Gi-Oh** (veja [README_IMAGES.md](README_IMAGES.md))
- **🔐 Alterar passcode** (carta ampliada no álbum e botão "Pass" em Gerenciar Cartas): usa `PATCH /api/cards/<id>/passcode`, valida o valor, mostra conflitos (409) e recarrega a imagem com cache-busting (veja [API_DOCS.md](API_DOCS.md))
- **📚 Android: tela "Coleções"** (lista plana com busca, progresso e contagens; veja [android-offline/README.md](android-offline/README.md))
- **Pokémon**: seleção de jogo, expansões por ano e gerenciamento de cartas na web e no Android; veja [README_POKEMON.md](README_POKEMON.md).
- **Valores manuais**: preço de compra e valor atual unitários em BRL, controles atômicos de quantidade e totais conhecidos com contagem de cópias sem valor; veja [API_DOCS.md](API_DOCS.md) e os READMEs de interface.

## 🛠️ Tecnologias

- **Backend**: Python + Flask
- **Banco de Dados**: SQLite
- **Frontend**: HTML/CSS/JavaScript
- **API REST**: Para integração e importação
- **Android**: Kotlin + Jetpack Compose + Room

## 🧩 Interfaces do Projeto

Este repositório mantém duas interfaces operacionais com backends distintos:

- **Flask (PC/Web)**: versão atual para localhost e futura hospedagem
- **Android (APK)**: versão com base local inicial e imagens remotas

### Como os dados são compartilhados

1. Use o Flask normalmente para cadastrar/editar coleção.
2. Exporte a seed local:

```bash
python outros/export_offline_seed.py
```

Use esse comando somente se o banco Flask contiver os dados Yu-Gi-Oh corretos;
para atualizar apenas Pokémon preservando os arrays antigos, acrescente
`--pokemon-only`. Veja as precauções em [README_POKEMON.md](README_POKEMON.md).
As seeds incluem quantidade de inventário e notas locais: revise privacidade e
conteúdo antes de compartilhar ou enviar qualquer asset.

3. Execute `python outros/sync_android_offline_assets.py` e abra `android-offline/` no Android Studio para gerar o APK.

O Android usa Room local e URLs remotas para imagens; seu inventário não é sincronizado com o Flask.

## 🚀 Instalação

```bash
# Clone o repositório
git clone https://github.com/seu-usuario/tcgCollection.git
cd tcgCollection

# Crie um ambiente virtual
python -m venv venv

# Ative o ambiente virtual
# Windows
venv\Scripts\activate
# Linux/Mac
source venv/bin/activate

# Instale as dependências
pip install -r requirements.txt
```

## ▶️ Como Usar

```bash
# Execute o servidor
python app.py

# Acesse no navegador
http://localhost:5000
```

### 📥 Importação em Massa (CSV)

Para importar muitas cartas de uma vez:

```bash
# 1. Prepare seu arquivo CSV (veja template_import.csv)
# 2. Execute o script de importação (localizado em outros/)
python outros\import_cards.py seu_arquivo.csv
```

Veja [README_IMPORT.md](README_IMPORT.md) para documentação completa.

## 📁 Estrutura do Projeto

```
tcgCollection/
├── app.py                      # Servidor principal Flask
├── models.py                   # Modelos de dados SQLAlchemy
├── requirements.txt            # Dependências Python
├── README.md                   # Este arquivo
├── android-offline/            # Projeto Android offline (APK)
├── shared/offline_seed/        # Camada de dados compartilhada para seed offline
├── API_DOCS.md                 # Documentação da API REST
├── GUIA_DE_USO.md              # Guia de uso completo
├── GUIA_ORICA_RAPIDO.md        # Guia rápido Oricas
├── GUIA_RAPIDO_IMPORT_ORICA.md # Guia importação Oricas
├── README_IMAGES.md            # Sistema de imagens
├── README_IMPORT.md            # Sistema de importação CSV
├── README_IMPORT_ORICA.md      # Importação de Oricas
├── README_ORICA.md             # Documentação Oricas
├── GIT_COMMANDS.md             # Comandos Git úteis
├── template_import.csv         # Template importação padrão
├── template_import_orica.csv   # Template importação Orica
├── exemplo_import.csv          # Exemplo de importação
├── static/                     # Arquivos estáticos (CSS, JS, imagens)
├── templates/                  # Templates HTML Jinja2
├── instance/                   # Banco de dados SQLite (auto-gerado)
└── outros/                     # Scripts auxiliares e utilitários
    ├── README.md               # Documentação dos scripts
    ├── check_*.py              # Scripts de verificação
    ├── clear_*.py              # Scripts de limpeza
    ├── debug_*.py              # Scripts de debug
    ├── fetch_*.py              # Scripts de fetch de imagens
    ├── fix_*.py                # Scripts de correção
    ├── migrate_*.py            # Scripts de migração de DB
    ├── test_*.py, test_*.js    # Scripts de teste
    ├── import_cards.py         # Importador CSV
    ├── export_offline_seed.py  # Exporta banco Flask para seed Android
    ├── sync_android_offline_assets.py # Copia seed + imagens para assets Android
    └── restore_orica_images.py # Restauração de imagens
```

## 📝 Licença

MIT License

## 👤 Autor

Texupdate - By Github Copilot