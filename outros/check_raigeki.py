from app import app, db, Card, Collection

with app.app_context():
    # Buscar cartas com Raigeki no nome da coleção LOB
    lob = Collection.query.filter_by(name='LOB').first()
    if lob:
        cards = Card.query.filter(
            Card.collection_id == lob.id,
            Card.name.like('%aigeki%')
        ).all()
        
        print(f'\nCartas com "aigeki" na coleção LOB:')
        print('='*80)
        for c in cards:
            print(f'ID: {c.id}')
            print(f'Nome: {c.name}')
            print(f'URL: {c.image_url}')
            print('-'*80)
