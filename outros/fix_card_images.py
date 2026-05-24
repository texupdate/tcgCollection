#!/usr/bin/env python3
"""
Script para corrigir imagens de cartas que estão incorretas.

Problema identificado:
- Alguns scripts usavam busca fuzzy (fname=) que retorna múltiplas cartas
- A primeira carta da lista nem sempre é a correta
- Ex: buscar "Raigeki" pode retornar "Anti-Raigeki" primeiro

Solução:
- Usar busca exata (name=) primeiro
- Se não encontrar, tentar variações do nome
- Priorizar cartas com nome exato
- Salvar o ID da carta do YGOPRODeck para futuras referências
"""

import requests
import time
from app import app, db, Card, Collection

YGOPRODECK_API = "https://db.ygoprodeck.com/api/v7/cardinfo.php"

def clean_card_name(name):
    """Remove sufixos como (as ...) do nome da carta"""
    if ' (as ' in name:
        return name.split(' (as ')[0].strip()
    return name.strip()

def fetch_card_image_exact(card_name):
    """
    Busca a imagem usando busca EXATA na API.
    Retorna: (image_url, card_id, api_name) ou (None, None, None)
    """
    try:
        clean_name = clean_card_name(card_name)
        
        # Busca EXATA usando name= (não fname=)
        params = {'name': clean_name}
        response = requests.get(YGOPRODECK_API, params=params, timeout=10)
        
        if response.ok:
            data = response.json()
            if 'data' in data and len(data['data']) > 0:
                card = data['data'][0]
                image_url = card['card_images'][0]['image_url']
                card_id = card['id']
                api_name = card['name']
                return image_url, card_id, api_name
        
        return None, None, None
        
    except Exception as e:
        print(f"    ✗ Erro: {e}")
        return None, None, None

def fetch_card_image_fuzzy(card_name):
    """
    Busca fuzzy quando busca exata falha.
    Retorna lista de possíveis matches para escolha manual.
    """
    try:
        clean_name = clean_card_name(card_name)
        
        # Busca FUZZY usando fname=
        params = {'fname': clean_name}
        response = requests.get(YGOPRODECK_API, params=params, timeout=10)
        
        if response.ok:
            data = response.json()
            if 'data' in data:
                results = []
                for card in data['data']:
                    results.append({
                        'name': card['name'],
                        'id': card['id'],
                        'type': card.get('type', 'Unknown'),
                        'image_url': card['card_images'][0]['image_url']
                    })
                return results
        
        return []
        
    except Exception as e:
        print(f"    ✗ Erro: {e}")
        return []

def fix_card_images(collection_name=None, dry_run=True):
    """
    Corrige imagens de cartas usando busca exata.
    
    Args:
        collection_name: Nome da coleção (None = todas)
        dry_run: Se True, apenas mostra o que seria feito
    """
    with app.app_context():
        # Buscar cartas
        query = Card.query.join(Collection)
        if collection_name:
            query = query.filter(Collection.name == collection_name)
        
        cards = query.all()
        
        print(f"\n{'='*80}")
        print(f"🔍 Analisando {len(cards)} cartas...")
        if dry_run:
            print("⚠️  MODO DRY-RUN - Nenhuma alteração será feita")
        print(f"{'='*80}\n")
        
        fixed = 0
        not_found = 0
        multiple_matches = 0
        already_correct = 0
        
        for i, card in enumerate(cards, 1):
            collection = db.session.get(Collection, card.collection_id)
            
            # Buscar nova imagem
            image_url, card_id, api_name = fetch_card_image_exact(card.name)
            
            if image_url:
                if card.image_url != image_url:
                    print(f"{i}. {collection.name} #{card.collection_number} - {card.name}")
                    print(f"   ❌ Antiga: {card.image_url}")
                    print(f"   ✅ Nova:   {image_url}")
                    print(f"   📝 API ID: {card_id} | Nome API: {api_name}")
                    
                    if not dry_run:
                        card.image_url = image_url
                        db.session.commit()
                        print(f"   💾 Atualizado!")
                    
                    fixed += 1
                else:
                    already_correct += 1
                    if i % 50 == 0:
                        print(f"✓ {i}/{len(cards)} processadas ({already_correct} corretas)")
            else:
                # Tentar busca fuzzy para debug
                matches = fetch_card_image_fuzzy(card.name)
                if matches:
                    print(f"{i}. {collection.name} #{card.collection_number} - {card.name}")
                    print(f"   ⚠️  Busca exata falhou, mas encontrou {len(matches)} matches:")
                    for match in matches[:5]:  # Mostrar apenas 5
                        print(f"      - {match['name']} (ID: {match['id']}, Type: {match['type']})")
                    multiple_matches += 1
                else:
                    print(f"{i}. {collection.name} #{card.collection_number} - {card.name}")
                    print(f"   ✗ Não encontrada na API")
                    not_found += 1
            
            # Rate limiting
            if i % 20 == 0:
                time.sleep(1)
        
        print(f"\n{'='*80}")
        print(f"📊 RESUMO:")
        print(f"   ✅ Imagens corrigidas: {fixed}")
        print(f"   ✓  Já estavam corretas: {already_correct}")
        print(f"   ⚠️  Múltiplos matches: {multiple_matches}")
        print(f"   ✗  Não encontradas: {not_found}")
        print(f"{'='*80}\n")
        
        if dry_run and fixed > 0:
            print("💡 Execute novamente com --apply para aplicar as mudanças")

if __name__ == '__main__':
    import sys
    
    dry_run = True
    collection_name = None
    
    # Parse argumentos
    if '--apply' in sys.argv:
        dry_run = False
    
    if '--collection' in sys.argv:
        idx = sys.argv.index('--collection')
        if idx + 1 < len(sys.argv):
            collection_name = sys.argv[idx + 1]
    
    # Executar
    fix_card_images(collection_name, dry_run)
