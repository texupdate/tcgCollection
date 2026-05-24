// Teste de paginação MFC
const minCardNumber = 0;
const maxCardNumber = 107;
const CARDS_FIRST_PAGE = 9;
const CARDS_PER_PAGE = 18;

const totalCards = maxCardNumber - minCardNumber + 1; // 108
const cardsAfterFirst = Math.max(0, totalCards - CARDS_FIRST_PAGE); // 99
const totalPages = 1 + Math.ceil(cardsAfterFirst / CARDS_PER_PAGE); // 1 + ceil(99/18) = 1 + 6 = 7

console.log(`Total cards: ${totalCards}`);
console.log(`Cards after first: ${cardsAfterFirst}`);
console.log(`Total pages: ${totalPages}`);
console.log('');

for (let page = 0; page < totalPages; page++) {
    let startCard, endCard;
    
    if (page === 0) {
        startCard = minCardNumber;
        endCard = Math.min(minCardNumber + CARDS_FIRST_PAGE - 1, maxCardNumber);
    } else {
        startCard = minCardNumber + CARDS_FIRST_PAGE + ((page - 1) * CARDS_PER_PAGE);
        endCard = Math.min(startCard + CARDS_PER_PAGE - 1, maxCardNumber);
    }
    
    const nextDisabled = page >= totalPages - 1;
    
    console.log(`Página ${page} (${page + 1}/${totalPages}): cartas ${startCard}-${endCard} | Next disabled: ${nextDisabled}`);
}

console.log('');
console.log('Teste da página 6:');
const page6 = 6;
console.log(`currentPage = ${page6}`);
console.log(`totalPages = ${totalPages}`);
console.log(`currentPage < totalPages - 1: ${page6 < totalPages - 1}`);
console.log(`Condição para avançar: ${page6 < totalPages - 1 ? 'TRUE - Pode avançar' : 'FALSE - Bloqueado'}`);
