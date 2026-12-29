"""Incrementos/decrementos atomicos compartilhados entre os dois jogos."""
from flask import jsonify
from sqlalchemy import case, func, update
from models import db
from money import MAX_QUANTITY


def change_quantity(model, identifier, delta):
    quantity = func.coalesce(model.quantity, 0)
    statement = update(model).where(model.id == identifier)
    if delta == 1:
        statement = statement.where(quantity < MAX_QUANTITY).values(quantity=quantity + 1)
    elif delta == -1:
        statement = statement.values(quantity=case((quantity > 0, quantity - 1), else_=0))
    else:
        raise ValueError('Delta invalido')
    result = db.session.execute(statement.execution_options(synchronize_session=False))
    if result.rowcount == 0:
        item = db.session.get(model, identifier)
        if item is None:
            return jsonify(message='Carta nao encontrada'), 404
        return jsonify(message='Quantidade maxima atingida'), 400
    # A transacao ainda detem a escrita; a resposta inclui o resultado deste delta.
    item = db.session.get(model, identifier)
    response = item.to_dict()
    db.session.commit()
    return jsonify(response)
