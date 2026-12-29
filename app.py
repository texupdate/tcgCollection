from flask import Flask, render_template, request, jsonify
from models import db, Card, Collection
import os
import re
import sqlite3
import tempfile
from contextlib import closing
from datetime import datetime
from sqlalchemy import text
from sqlalchemy.exc import IntegrityError
from pokemon_api import pokemon_api
from money import parse_money, parse_quantity, totals
from inventory import change_quantity

app = Flask(__name__)
app.register_blueprint(pokemon_api)

# Configuração do banco de dados
basedir = os.path.abspath(os.path.dirname(__file__))
app.config['SQLALCHEMY_DATABASE_URI'] = os.getenv(
    'TCG_DATABASE_URI',
    'sqlite:///' + os.path.join(basedir, 'instance', 'tcg_collection.db')
)
app.config['SQLALCHEMY_TRACK_MODIFICATIONS'] = False
app.config['SECRET_KEY'] = 'dev-secret-key-change-in-production'

# Inicializa o banco de dados
db.init_app(app)


def ensure_schema_updates():
    """Aplica evoluções simples de schema para bancos SQLite existentes."""
    columns = db.session.execute(text("PRAGMA table_info(collections)")).fetchall()
    column_names = {col[1] for col in columns}

    if 'folder_name' not in column_names:
        db.session.execute(text("ALTER TABLE collections ADD COLUMN folder_name VARCHAR(120) DEFAULT 'Sem Pasta'"))
        db.session.execute(text("UPDATE collections SET folder_name = 'Sem Pasta' WHERE folder_name IS NULL OR folder_name = ''"))
        db.session.commit()

    # Serializa a deteccao e a migracao entre processos Flask/reloader.
    db.session.execute(text("BEGIN IMMEDIATE"))
    pokemon_columns = {col[1] for col in db.session.execute(text("PRAGMA table_info(pokemon_cards)"))}
    missing = [col for col in ('purchase_price', 'current_value') if col not in pokemon_columns]
    if pokemon_columns and missing:
        # SQLite backup API inclui WAL; nunca substitui um backup anterior.
        path = db.engine.url.database
        if path and path != ':memory:' and os.path.isfile(path):
            fd, backup = tempfile.mkstemp(prefix='tcg_pre_money_', suffix='.db',
                                           dir=os.path.dirname(os.path.abspath(path)))
            os.close(fd)
            try:
                with closing(sqlite3.connect(path)) as source, closing(sqlite3.connect(backup)) as target:
                    source.backup(target)
            except Exception:
                os.unlink(backup)
                raise
        for col in missing:
            db.session.execute(text(f'ALTER TABLE pokemon_cards ADD COLUMN {col} FLOAT'))
    db.session.commit()

# Cria as tabelas se não existirem
with app.app_context():
    os.makedirs('instance', exist_ok=True)
    db.create_all()
    ensure_schema_updates()


def normalize_pass_code(value):
    """Normaliza pass code para string numérica quando possível."""
    if value is None:
        return None

    raw_value = str(value).strip()
    if not raw_value:
        return None

    digits_only = re.sub(r'\D', '', raw_value)
    return digits_only or raw_value


def build_ygoprodeck_image_url(pass_code):
    """Monta URL padrão de imagem do YGOPRODeck a partir do pass code."""
    return f'https://images.ygoprodeck.com/images/cards/{pass_code}.jpg'

@app.route('/')
def index():
    """Página inicial - menu principal"""
    return render_template('home.html')

@app.route('/viewer')
def viewer():
    """Página de visualização - álbum de cartas"""
    return render_template('index.html')

@app.route('/manage')
def manage():
    """Redireciona para gerenciar coleções (compatibilidade)"""
    return render_template('manage.html')

@app.route('/manage_collections')
def manage_collections():
    """Página de gerenciamento de pastas/coleções"""
    return render_template('manage_collections.html')

@app.route('/manage_cards')
def manage_cards():
    """Página de gerenciamento de cartas"""
    return render_template('manage_cards.html')

# ============= COLLECTIONS ENDPOINTS =============

@app.route('/api/collections', methods=['GET'])
def get_collections():
    """Retorna todas as coleções"""
    collections = Collection.query.all()
    grouped = {}
    for collection_id, quantity, value in db.session.query(Card.collection_id, Card.quantity, Card.current_value):
        grouped.setdefault(collection_id, []).append((quantity, value))
    return jsonify([dict(c.to_dict(), **totals(grouped.get(c.id, []))) for c in collections])

@app.route('/api/collections/<int:collection_id>', methods=['GET'])
def get_collection(collection_id):
    """Retorna uma coleção específica por ID"""
    collection = Collection.query.get_or_404(collection_id)
    values = db.session.query(Card.quantity, Card.current_value).filter_by(collection_id=collection_id)
    return jsonify(dict(collection.to_dict(), **totals(values)))

@app.route('/api/collections/by-name/<collection_name>', methods=['GET'])
def get_collection_by_name(collection_name):
    """Retorna uma coleção específica por nome"""
    collection = Collection.query.filter_by(name=collection_name).first_or_404()
    values = db.session.query(Card.quantity, Card.current_value).filter_by(collection_id=collection.id)
    return jsonify(dict(collection.to_dict(), **totals(values)))

@app.route('/api/collections', methods=['POST'])
def add_collection():
    """Adiciona uma nova coleção"""
    data = request.get_json()
    
    new_collection = Collection(
        name=data.get('name'),
        description=data.get('description'),
        total_cards=data.get('total_cards', 0),
        serie=data.get('serie', 1),
        folder_name=data.get('folder_name', 'Sem Pasta')
    )
    
    db.session.add(new_collection)
    db.session.commit()
    
    return jsonify(new_collection.to_dict()), 201

@app.route('/api/collections/<int:collection_id>', methods=['PUT'])
def update_collection(collection_id):
    """Atualiza uma coleção"""
    collection = Collection.query.get_or_404(collection_id)
    data = request.get_json()
    
    collection.name = data.get('name', collection.name)
    collection.description = data.get('description', collection.description)
    collection.total_cards = data.get('total_cards', collection.total_cards)
    collection.serie = data.get('serie', collection.serie)
    collection.folder_name = data.get('folder_name', collection.folder_name)
    collection.notes = data.get('notes', collection.notes)
    
    db.session.commit()
    
    return jsonify(collection.to_dict())

@app.route('/api/collections/<int:collection_id>', methods=['DELETE'])
def delete_collection(collection_id):
    """Remove uma coleção"""
    collection = Collection.query.get_or_404(collection_id)
    db.session.delete(collection)
    db.session.commit()
    
    return jsonify({'message': 'Collection deleted successfully'}), 200
@app.route('/api/collections/<int:collection_id>/notes', methods=['PUT'])
def update_collection_notes(collection_id):
    """Atualiza apenas as anotações de uma coleção"""
    collection = Collection.query.get_or_404(collection_id)
    data = request.get_json()
    
    collection.notes = data.get('notes', '')
    db.session.commit()
    
    return jsonify({'notes': collection.notes})


@app.route('/api/collections/folders/rename', methods=['PUT'])
def rename_folder():
    """Renomeia uma pasta lógica dentro de uma série."""
    data = request.get_json() or {}

    serie = data.get('serie')
    old_name = (data.get('old_name') or '').strip()
    new_name = (data.get('new_name') or '').strip()

    if serie is None:
        return jsonify({'message': 'Serie e obrigatoria'}), 400

    if not old_name or not new_name:
        return jsonify({'message': 'Nome antigo e novo nome sao obrigatorios'}), 400

    collections = Collection.query.filter_by(serie=serie, folder_name=old_name).all()
    if not collections:
        return jsonify({'message': 'Pasta nao encontrada para a serie informada'}), 404

    for collection in collections:
        collection.folder_name = new_name

    db.session.commit()

    return jsonify({'message': 'Pasta renomeada com sucesso', 'updated_count': len(collections)})
# ============= CARDS ENDPOINTS =============

@app.route('/api/collections/<int:collection_id>/cards', methods=['GET'])
def get_collection_cards(collection_id):
    """Retorna todas as cartas de uma coleção ordenadas por número"""
    page = request.args.get('page', 1, type=int)
    cards = Card.query.filter_by(collection_id=collection_id).order_by(Card.collection_number).all()
    
    # Retorna todas as cartas sem paginação (faremos no frontend)
    return jsonify([card.to_dict() for card in cards])

@app.route('/api/cards', methods=['GET'])
def get_cards():
    """Retorna cartas com filtros opcionais"""
    collection_id = request.args.get('collection_id', type=int)
    search = request.args.get('search', type=str)
    tipoOrigem = request.args.get('tipoOrigem', type=str)
    
    query = Card.query
    
    # Filtrar por coleção
    if collection_id:
        query = query.filter_by(collection_id=collection_id)
    
    # Filtrar por nome (busca parcial)
    if search:
        query = query.filter(Card.name.ilike(f'%{search}%'))
    
    # Filtrar por tipo de origem
    if tipoOrigem:
        query = query.filter_by(tipoOrigem=tipoOrigem)
    
    cards = query.order_by(Card.collection_id, Card.collection_number).all()
    
    # Adicionar nome da coleção a cada carta
    result = []
    for card in cards:
        card_dict = card.to_dict()
        if card.collection:
            card_dict['collection_name'] = card.collection.name
        result.append(card_dict)
    
    return jsonify(result)

@app.route('/api/cards/<int:card_id>', methods=['GET'])
def get_card(card_id):
    """Retorna uma carta específica"""
    card = Card.query.get_or_404(card_id)
    return jsonify(card.to_dict())


def validate_card_payload(data):
    """Valida payload de criação/atualização de carta e normaliza campos."""
    if not isinstance(data, dict):
        return None, 'Payload invalido'

    collection_id = data.get('collection_id')
    collection_name = (data.get('collection_name') or '').strip()

    if collection_id is not None and collection_id != '':
        try:
            collection_id = int(collection_id)
        except (TypeError, ValueError):
            return None, 'collection_id deve ser um numero inteiro'

        if not Collection.query.get(collection_id):
            return None, 'Colecao informada nao existe'
    else:
        if not collection_name:
            return None, 'Informe collection_id ou collection_name'

        collection = Collection.query.filter(Collection.name.ilike(collection_name)).first()
        if not collection:
            return None, 'Colecao informada nao existe'

        collection_id = collection.id

    try:
        collection_number = int(data.get('collection_number'))
    except (TypeError, ValueError):
        return None, 'collection_number deve ser um numero inteiro'

    if collection_number < 0:
        return None, 'collection_number deve ser maior ou igual a 0'

    name = (data.get('name') or '').strip()
    if not name:
        return None, 'Nome da carta e obrigatorio'

    try:
        quantity = parse_quantity(data.get('quantity', 0))
        purchase_price = parse_money(data.get('purchase_price'))
        current_value = parse_money(data.get('current_value'))
    except ValueError as exc:
        return None, str(exc)

    normalized_pass_code = normalize_pass_code(data.get('card_number'))

    image_url = (data.get('image_url') or '').strip() or None
    if normalized_pass_code:
        # Regra de consistência: pass code sempre define a URL de imagem.
        image_url = build_ygoprodeck_image_url(normalized_pass_code)

    normalized = {
        'collection_id': collection_id,
        'collection_number': collection_number,
        'name': name,
        'set_name': data.get('set_name'),
        'card_number': normalized_pass_code,
        'rarity': data.get('rarity'),
        'card_type': data.get('card_type'),
        'tipoOrigem': data.get('tipoOrigem', 'Konami'),
        'quantity': quantity,
        'condition': data.get('condition'),
        'language': data.get('language', 'Português'),
        'notes': data.get('notes'),
        'image_url': image_url,
        'purchase_price': purchase_price,
        'current_value': current_value
    }

    return normalized, None

@app.route('/api/cards', methods=['POST'])
def add_card():
    """Adiciona uma nova carta à coleção"""
    data = request.get_json() or {}
    normalized, error = validate_card_payload(data)

    if error:
        return jsonify({'message': error}), 400

    new_card = Card(**normalized)

    try:
        db.session.add(new_card)
        db.session.commit()
    except IntegrityError:
        db.session.rollback()
        return jsonify({'message': 'Ja existe carta com esse numero nessa colecao'}), 409

    return jsonify(new_card.to_dict()), 201


@app.route('/api/cards/bulk', methods=['POST'])
def add_cards_bulk():
    """Adiciona cartas em lote com retorno de sucesso/erro por linha."""
    data = request.get_json() or {}
    cards_payload = data.get('cards', [])

    if not isinstance(cards_payload, list) or len(cards_payload) == 0:
        return jsonify({'message': 'Informe um array nao vazio em cards'}), 400

    created = []
    errors = []

    for index, payload in enumerate(cards_payload, start=1):
        normalized, validation_error = validate_card_payload(payload)
        if validation_error:
            errors.append({'line': index, 'message': validation_error, 'payload': payload})
            continue

        if Card.query.filter_by(
            collection_id=normalized['collection_id'],
            collection_number=normalized['collection_number']
        ).first():
            errors.append({
                'line': index,
                'message': 'Ja existe carta com esse numero nessa colecao',
                'payload': payload
            })
            continue

        new_card = Card(**normalized)

        try:
            db.session.add(new_card)
            db.session.commit()
            created.append(new_card.to_dict())
        except IntegrityError:
            db.session.rollback()
            errors.append({
                'line': index,
                'message': 'Falha de integridade ao inserir carta',
                'payload': payload
            })

    status_code = 201 if len(errors) == 0 else 200
    return jsonify({
        'created_count': len(created),
        'error_count': len(errors),
        'created': created,
        'errors': errors
    }), status_code

@app.route('/api/cards/<int:card_id>', methods=['PUT'])
def update_card(card_id):
    """Atualiza uma carta existente"""
    card = Card.query.get_or_404(card_id)
    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        return jsonify({'message': 'Payload invalido'}), 400

    try:
        parsed_quantity = parse_quantity(data['quantity']) if 'quantity' in data else None
        prices = {key: parse_money(data[key]) for key in ('purchase_price', 'current_value') if key in data}
    except ValueError as exc:
        return jsonify({'message': str(exc)}), 400

    if 'quantity' in data:
        card.quantity = parsed_quantity
    
    card.name = data.get('name', card.name)
    card.collection_number = data.get('collection_number', card.collection_number)
    card.set_name = data.get('set_name', card.set_name)
    card.card_number = data.get('card_number', card.card_number)
    card.rarity = data.get('rarity', card.rarity)
    card.card_type = data.get('card_type', card.card_type)
    card.tipoOrigem = data.get('tipoOrigem', card.tipoOrigem)
    card.condition = data.get('condition', card.condition)
    card.language = data.get('language', card.language)
    card.notes = data.get('notes', card.notes)
    if 'image_url' in data:
        card.image_url = (data.get('image_url') or '').strip() or None
    for key, value in prices.items():
        setattr(card, key, value)

    if 'card_number' in data:
        normalized_pass_code = normalize_pass_code(data.get('card_number'))
        card.card_number = normalized_pass_code

        # Ao atualizar pass code, a imagem deve refletir o novo valor.
        if normalized_pass_code:
            card.image_url = build_ygoprodeck_image_url(normalized_pass_code)
        elif 'image_url' not in data:
            card.image_url = None
    
    db.session.commit()
    
    return jsonify(card.to_dict())

@app.route('/api/cards/<int:card_id>', methods=['DELETE'])
def delete_card(card_id):
    """Remove uma carta da coleção"""
    card = Card.query.get_or_404(card_id)
    db.session.delete(card)
    db.session.commit()
    
    return jsonify({'message': 'Card deleted successfully'}), 200

PASSCODE_MAX_DIGITS = 10


def parse_passcode_strict(value):
    """Valida e normaliza um passcode vindo do endpoint dedicado.

    Aceita inteiro positivo ou string composta apenas por digitos (ate 10 digitos).
    Zeros a esquerda sao removidos (a API YGOPRODeck usa o id inteiro).
    Retorna (passcode_str, erro).
    """
    if value is None or isinstance(value, bool):
        return None, 'passcode e obrigatorio e deve ser um numero inteiro'

    if isinstance(value, int):
        raw = str(value)
    elif isinstance(value, str):
        raw = value.strip()
    else:
        return None, 'passcode deve ser um numero inteiro'

    if not raw.isascii() or not raw.isdigit():
        return None, 'passcode deve conter apenas digitos'

    normalized = str(int(raw))
    if int(normalized) <= 0:
        return None, 'passcode deve ser maior que 0'

    if len(normalized) > PASSCODE_MAX_DIGITS:
        return None, f'passcode deve ter no maximo {PASSCODE_MAX_DIGITS} digitos'

    return normalized, None


@app.route('/api/cards/<int:card_id>/passcode', methods=['PATCH'])
def update_card_passcode(card_id):
    """Atualiza o passcode (card_number) e a URL de imagem derivada.

    Nao ha cache de imagem no servidor; a URL nova (por passcode) invalida
    naturalmente caches de navegador/Android, que sao indexados pela URL.
    """
    card = db.session.get(Card, card_id)
    if card is None:
        return jsonify({'message': 'Carta nao encontrada'}), 404

    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        return jsonify({'message': 'Payload invalido: envie um JSON objeto com o campo passcode'}), 400

    new_passcode, error = parse_passcode_strict(data.get('passcode'))
    if error:
        return jsonify({'message': error}), 400

    # Duplicata: outra carta da mesma colecao ja usa esse passcode.
    conflict = Card.query.filter(
        Card.collection_id == card.collection_id,
        Card.card_number == new_passcode,
        Card.id != card.id
    ).first()
    if conflict:
        return jsonify({
            'message': 'Ja existe outra carta com esse passcode nessa colecao',
            'conflict': {
                'id': conflict.id,
                'collection_number': conflict.collection_number,
                'name': conflict.name
            }
        }), 409

    previous_passcode = card.card_number
    previous_image_url = card.image_url
    new_image_url = build_ygoprodeck_image_url(new_passcode)

    card.card_number = new_passcode
    card.image_url = new_image_url

    try:
        db.session.commit()
    except IntegrityError:
        db.session.rollback()
        return jsonify({'message': 'Falha de integridade ao atualizar passcode'}), 409

    response = jsonify({
        **card.to_dict(),
        'previous_passcode': previous_passcode,
        'previous_image_url': previous_image_url,
        'image_url_changed': previous_image_url != new_image_url
    })
    response.headers['Cache-Control'] = 'no-store'
    return response


CARD_NAME_MAX_LENGTH = 200  # Card.name = String(200)


def parse_card_name_strict(value):
    """Valida e normaliza o nome de uma carta (trim, nao vazio, ate 200 chars).

    Retorna (name, erro).
    """
    if not isinstance(value, str):
        return None, 'name e obrigatorio e deve ser um texto'

    normalized = value.strip()
    if not normalized:
        return None, 'name nao pode ser vazio'

    if len(normalized) > CARD_NAME_MAX_LENGTH:
        return None, f'name deve ter no maximo {CARD_NAME_MAX_LENGTH} caracteres'

    return normalized, None


@app.route('/api/cards/<int:card_id>/name', methods=['PATCH'])
def update_card_name(card_id):
    """Atualiza apenas o nome da carta (trim, nao vazio) e o updated_at."""
    card = db.session.get(Card, card_id)
    if card is None:
        return jsonify({'message': 'Carta nao encontrada'}), 404

    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        return jsonify({'message': 'Payload invalido: envie um JSON objeto com o campo name'}), 400

    new_name, error = parse_card_name_strict(data.get('name'))
    if error:
        return jsonify({'message': error}), 400

    previous_name = card.name
    card.name = new_name
    # Explicito para garantir a atualizacao mesmo quando o nome nao muda.
    card.updated_at = datetime.utcnow()

    try:
        db.session.commit()
    except IntegrityError:
        db.session.rollback()
        return jsonify({'message': 'Falha de integridade ao atualizar nome'}), 409

    response = jsonify({
        **card.to_dict(),
        'previous_name': previous_name,
        'name_changed': previous_name != new_name
    })
    response.headers['Cache-Control'] = 'no-store'
    return response


@app.route('/api/cards/<int:card_id>/increment', methods=['POST'])
def increment_card_quantity(card_id):
    """Incrementa a quantidade de uma carta"""
    return change_quantity(Card, card_id, 1)

@app.route('/api/cards/<int:card_id>/decrement', methods=['POST'])
def decrement_card_quantity(card_id):
    """Decrementa a quantidade de uma carta"""
    return change_quantity(Card, card_id, -1)

@app.route('/api/cards/<int:card_id>/toggle-origem', methods=['POST'])
def toggle_card_origem(card_id):
    """Alterna entre Konami e Orica"""
    card = Card.query.get_or_404(card_id)
    
    # Toggle: Konami <-> Orica
    card.tipoOrigem = 'Orica' if card.tipoOrigem == 'Konami' else 'Konami'
    
    db.session.commit()
    
    return jsonify(card.to_dict())

@app.route('/api/stats', methods=['GET'])
def get_stats():
    """Retorna estatísticas da coleção"""
    total_cards = db.session.query(db.func.sum(Card.quantity)).scalar() or 0
    unique_cards = Card.query.count()
    values = totals(db.session.query(Card.quantity, Card.current_value))
    total_collections = Collection.query.count()
    
    return jsonify({
        'total_cards': int(total_cards),
        'unique_cards': unique_cards,
        **values,
        'total_collections': total_collections
    })

if __name__ == '__main__':
    host = os.getenv('FLASK_HOST', '127.0.0.1')
    port = int(os.getenv('FLASK_PORT', '5000'))
    app.run(debug=True, host=host, port=port)
