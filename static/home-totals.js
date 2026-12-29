(() => {
    'use strict';
    async function load(game, url) {
        const element = document.getElementById(`total-${game}`);
        if (!element) return;
        try {
            const response = await fetch(url, { headers: { Accept: 'application/json' } });
            if (!response.ok) throw new Error('HTTP ' + response.status);
            element.textContent = ManualValues.formatTotal(await response.json());
        } catch (_) {
            element.textContent = 'Indisponível';
        }
    }
    load('yugioh', '/api/stats');
    load('pokemon', '/api/pokemon/stats');
})();
