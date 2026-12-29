"""API separada para o catalogo e inventario Pokemon."""
from flask import Blueprint, jsonify, request
from models import PokemonCard, PokemonSet, db
from money import parse_money, parse_quantity, totals
from inventory import change_quantity

pokemon_api = Blueprint('pokemon_api', __name__, url_prefix='/api/pokemon')


@pokemon_api.get('/sets')
def sets():
    year = request.args.get('year')
    if year is not None and (len(year) != 4 or not year.isascii() or not year.isdigit()
                             or not 2014 <= int(year) <= 2026):
        return jsonify(message='year deve estar entre 2014 e 2026'), 400
    query = db.session.query(
        PokemonSet,
        db.func.count(PokemonCard.id),
        db.func.coalesce(db.func.sum(db.case((PokemonCard.quantity > 0, 1), else_=0)), 0)
    ).outerjoin(PokemonCard, PokemonSet.id == PokemonCard.set_id)
    if year is not None:
        query = query.filter(PokemonSet.release_date.like(f'{int(year):04d}-%'))
    query = query.group_by(PokemonSet.id).order_by(PokemonSet.release_date, PokemonSet.id)
    grouped = {}
    for set_id, quantity, value in db.session.query(PokemonCard.set_id, PokemonCard.quantity, PokemonCard.current_value):
        grouped.setdefault(set_id, []).append((quantity, value))
    return jsonify([dict(item.to_dict(), cards_count=count, owned_cards=owned,
                         **totals(grouped.get(item.id, [])))
                    for item, count, owned in query])


@pokemon_api.get('/stats')
def stats():
    return jsonify(totals(db.session.query(PokemonCard.quantity, PokemonCard.current_value)))


@pokemon_api.get('/sets/<set_id>/cards')
def cards(set_id):
    if db.session.get(PokemonSet, set_id) is None:
        return jsonify(message='Colecao nao encontrada'), 404
    items = PokemonCard.query.filter_by(set_id=set_id).order_by(PokemonCard.position, PokemonCard.id)
    return jsonify([item.to_dict() for item in items])


@pokemon_api.get('/cards/<card_id>')
def card(card_id):
    item = db.session.get(PokemonCard, card_id)
    return (jsonify(item.to_dict()) if item else (jsonify(message='Carta nao encontrada'), 404))


@pokemon_api.patch('/cards/<card_id>')
def update_card(card_id):
    item = db.session.get(PokemonCard, card_id)
    if item is None:
        return jsonify(message='Carta nao encontrada'), 404
    data = request.get_json(silent=True)
    if not isinstance(data, dict) or not data or set(data) - {'quantity', 'notes', 'purchase_price', 'current_value'}:
        return jsonify(message='Payload invalido'), 400
    try:
        if 'quantity' in data:
            if type(data['quantity']) is not int:
                raise ValueError('quantity deve ser inteiro entre 0 e 2147483647')
            data['quantity'] = parse_quantity(data['quantity'])
        for key in ('purchase_price', 'current_value'):
            if key in data:
                data[key] = parse_money(data[key])
    except ValueError as exc:
        return jsonify(message=str(exc)), 400
    if 'notes' in data and (not isinstance(data['notes'], str) or len(data['notes']) > 10000):
        return jsonify(message='notes deve ser texto de ate 10000 caracteres'), 400
    for key, value in data.items():
        setattr(item, key, value)
    db.session.commit()
    return jsonify(item.to_dict())


@pokemon_api.post('/cards/<card_id>/increment')
def increment_card(card_id):
    return change_quantity(PokemonCard, card_id, 1)


@pokemon_api.post('/cards/<card_id>/decrement')
def decrement_card(card_id):
    return change_quantity(PokemonCard, card_id, -1)
