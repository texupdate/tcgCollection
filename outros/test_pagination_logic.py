import math

# Teste de paginação MFC
minCardNumber = 0
maxCardNumber = 107
CARDS_FIRST_PAGE = 9
CARDS_PER_PAGE = 18

totalCards = maxCardNumber - minCardNumber + 1  # 108
cardsAfterFirst = max(0, totalCards - CARDS_FIRST_PAGE)  # 99
totalPages = 1 + math.ceil(cardsAfterFirst / CARDS_PER_PAGE)  # 1 + ceil(99/18) = 1 + 6 = 7

print(f'Total cards: {totalCards}')
print(f'Cards after first: {cardsAfterFirst}')
print(f'Total pages: {totalPages}')
print()

for page in range(totalPages):
    if page == 0:
        startCard = minCardNumber
        endCard = min(minCardNumber + CARDS_FIRST_PAGE - 1, maxCardNumber)
    else:
        startCard = minCardNumber + CARDS_FIRST_PAGE + ((page - 1) * CARDS_PER_PAGE)
        endCard = min(startCard + CARDS_PER_PAGE - 1, maxCardNumber)
    
    nextDisabled = page >= totalPages - 1
    
    print(f'Página {page} ({page + 1}/{totalPages}): cartas {startCard}-{endCard} | Next disabled: {nextDisabled}')

print()
print('Teste da página 5 (6/7):')
page5 = 5
print(f'currentPage = {page5}')
print(f'totalPages = {totalPages}')
print(f'currentPage < totalPages - 1: {page5 < totalPages - 1}')
print(f'Condição para avançar: {"TRUE - Pode avançar ✓" if page5 < totalPages - 1 else "FALSE - Bloqueado ❌"}')

print()
print('Teste da página 6 (7/7):')
page6 = 6
print(f'currentPage = {page6}')
print(f'totalPages = {totalPages}')
print(f'currentPage < totalPages - 1: {page6 < totalPages - 1}')
print(f'Condição para avançar: {"TRUE - Pode avançar ✓" if page6 < totalPages - 1 else "FALSE - Bloqueado ❌"}')
