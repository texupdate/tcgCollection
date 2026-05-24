import requests

# Testar busca por "Raigeki" na API
url = "https://db.ygoprodeck.com/api/v7/cardinfo.php"

print("=== Teste de busca por 'Raigeki' ===\n")

# Teste 1: Busca por nome (name parameter)
print("1. Busca com ?name=Raigeki")
response = requests.get(url, params={'name': 'Raigeki'})
if response.ok:
    data = response.json()
    if 'data' in data:
        for card in data['data']:
            print(f"   - {card['name']} (ID: {card['id']})")
            print(f"     URL: {card['card_images'][0]['image_url']}")
else:
    print(f"   Erro: {response.status_code}")

print("\n2. Busca com ?fname=Raigeki (fuzzy search)")
response = requests.get(url, params={'fname': 'Raigeki'})
if response.ok:
    data = response.json()
    if 'data' in data:
        print(f"   Encontrou {len(data['data'])} cartas:")
        for card in data['data'][:10]:  # Mostrar apenas primeiras 10
            print(f"   - {card['name']} (ID: {card['id']})")
else:
    print(f"   Erro: {response.status_code}")

print("\n3. URLs diretas:")
print("   Raigeki: https://images.ygoprodeck.com/images/cards/12580477.jpg")
print("   Anti-Raigeki: https://images.ygoprodeck.com/images/cards/42364257.jpg")
