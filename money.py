"""Regras comuns para valores manuais em BRL e quantidades."""
from decimal import Decimal, InvalidOperation, ROUND_HALF_UP
import re

CENT = Decimal('0.01')
MAX_PRICE = Decimal('999999999.99')
MAX_QUANTITY = 2147483647


def parse_money(value):
    if value is None:
        return None
    if isinstance(value, bool) or not isinstance(value, (str, int, float)):
        raise ValueError('Valor deve ser numero em BRL ou null')
    raw = str(value).strip().replace(',', '.')
    try:
        if (len(raw) > 64 or not re.fullmatch(
                r'[+-]?(?:[0-9]+(?:\.[0-9]*)?|\.[0-9]+)(?:[eE][+-]?[0-9]{1,2})?', raw)):
            raise ValueError('Valor monetario invalido')
        amount = Decimal(raw)
        if (not amount.is_finite() or not -12 <= amount.as_tuple().exponent <= 12
                or amount < 0 or amount > MAX_PRICE):
            raise ValueError('Valor fora do intervalo permitido')
        return float(amount.quantize(CENT, rounding=ROUND_HALF_UP))
    except InvalidOperation as exc:
        raise ValueError('Valor monetario invalido') from exc


def parse_quantity(value):
    if isinstance(value, bool) or not (type(value) is int or
            isinstance(value, str) and value.isascii() and value.isdigit()):
        raise ValueError('quantity deve ser inteiro entre 0 e 2147483647')
    quantity = int(value)
    if not 0 <= quantity <= MAX_QUANTITY:
        raise ValueError('quantity deve ser inteiro entre 0 e 2147483647')
    return quantity


def totals(rows):
    """Total conhecido; copias sem valor sao informadas separadamente."""
    amount = Decimal(0)
    missing = 0
    for quantity, value in rows:
        quantity = quantity or 0
        if value is None:
            missing += quantity
        else:
            amount += Decimal(str(value)).quantize(CENT, rounding=ROUND_HALF_UP) * quantity
    amount = amount.quantize(CENT)
    return {'total_value': float(amount), 'total_value_exact': str(amount), 'unpriced_quantity': missing}
