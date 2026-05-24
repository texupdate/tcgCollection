from app import app, db, Card, Collection

with app.app_context():
    mfc = Collection.query.filter_by(name='MFC').first()
    print(f'MFC Collection - ID: {mfc.id}, Total Cards: {mfc.total_cards}')
    
    cards = Card.query.filter_by(collection_id=mfc.id).order_by(Card.collection_number).all()
    nums = [c.collection_number for c in cards]
    
    print(f'\nTotal cards in DB: {len(cards)}')
    print(f'Range: {min(nums)} to {max(nums)}')
    
    print(f'\nCards 99-107:')
    for n in range(99, 108):
        card = next((c for c in cards if c.collection_number == n), None)
        if card:
            print(f'  #{n}: {card.name} ✓')
        else:
            print(f'  #{n}: MISSING ❌')
    
    missing = [n for n in range(99, 108) if n not in nums]
    print(f'\nMissing cards: {missing if missing else "None"}')
    
    # Verificar se existem duplicatas
    from collections import Counter
    duplicates = {num: count for num, count in Counter(nums).items() if count > 1}
    if duplicates:
        print(f'\nDuplicate card numbers: {duplicates}')
