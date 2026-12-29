# Comandos Git - tcgCollection

## ✅ Já executado
O repositório já foi inicializado e o commit inicial já foi feito; não repita
essa etapa para mudanças futuras.

## 📤 Próximos passos para publicar no GitHub

### 1. Criar repositório no GitHub
Acesse: https://github.com/new
- Nome do repositório: **tcgCollection**
- Descrição: Sistema de gerenciamento de coleção de cartas TCG
- Público ou Privado (sua escolha)
- **NÃO** marque "Initialize with README" (já temos um)

### 2. Conectar ao repositório remoto
```bash
# Substitua 'seu-usuario' pelo seu usuário do GitHub
git remote add origin https://github.com/seu-usuario/tcgCollection.git

# Verificar se o remote foi adicionado
git remote -v
```

### 3. Enviar código para o GitHub
Antes de enviar, revise os commits e obtenha aprovação explícita separada para
o push, incluindo o remoto e a branch de destino.

```bash
# Primeira vez (cria a branch main e faz push)
git branch -M main
git push -u origin main
```

### 4. Comandos úteis para o dia a dia

```bash
# Ver status dos arquivos
git status

# Adicionar somente arquivos específicos já revisados
git add caminho/do/arquivo

# Conferir integralmente o que será commitado
git diff --cached --check
git diff --cached

# Fazer commit
git commit -m "Descrição das mudanças"

# Enviar para o GitHub
git push

# Puxar mudanças do GitHub
git pull

# Ver histórico de commits
git log --oneline

# Criar nova branch
git checkout -b nome-da-branch

# Voltar para branch main
git checkout main
```

## 🚀 Comandos para rodar o projeto

```bash
# Entrar na pasta do projeto
cd c:\Documentos\GitHub\Git_tex\tcgCollection

# Criar ambiente virtual (primeira vez)
python -m venv venv

# Ativar ambiente virtual
venv\Scripts\activate

# Instalar dependências (primeira vez)
pip install -r requirements.txt

# Rodar o servidor
python app.py

# Acessar no navegador
# http://localhost:5000
```

## 📝 Dicas

- Sempre ative o ambiente virtual antes de rodar o projeto
- Faça commits regulares com mensagens descritivas
- Use branches para desenvolver novas funcionalidades
- Mantenha o .gitignore atualizado para não commitar arquivos desnecessários
- Revise seeds, backups e bancos antes de compartilhar ou incluí-los no staging,
  com aprovação explícita para o plano de stage/commit. Inventário de cartas,
  notas sobre cartas e arquivos de banco não são sensíveis por si só: avalie o
  contexto e evidências concretas. Havendo suspeita, verifique localmente apenas
  o necessário, sem divulgar valores sensíveis; não inclua nem envie segredos ou
  dados sensíveis.
- Com o plano exato de stage/commit explicitamente aprovado pelo proprietário,
  confira estado e conteúdo e execute-o sem repetir a aprovação se não houver
  mudanças relevantes, ambiguidade real ou risco concreto. Não exija hashes
  previamente aprovados que não faziam parte do plano. Informe bloqueios com
  motivos específicos e não afirme risco concreto sem evidência.
- Push exige aprovação explícita separada para o commit e o destino; confira
  novamente branch, remoto e commits antes de enviar.
