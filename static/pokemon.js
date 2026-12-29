(() => {
    'use strict';

    const app = document.getElementById('pokemon-app');
    const year = Number(app.dataset.year);
    const setId = app.dataset.set;
    const status = document.getElementById('pokemon-status');
    const list = document.getElementById('pokemon-list');
    let cards = [];
    let visibleCards = [];
    let selectedId = null;
    let saving = false;
    let page = 1;
    const pageSize = 50;
    let totalRequestId = 0;
    const zoom = document.getElementById('pokemon-zoom');

    function text(tag, value) {
        const element = document.createElement(tag);
        element.textContent = value;
        return element;
    }

    function detailUrl(id) {
        const url = new URL(window.location.pathname, window.location.origin);
        url.searchParams.set('game', 'pokemon');
        url.searchParams.set('year', String(year));
        url.searchParams.set('set', id);
        return url.pathname + url.search;
    }

    async function getJson(url) {
        const response = await fetch(url, { headers: { Accept: 'application/json' } });
        if (!response.ok) throw new Error('HTTP ' + response.status);
        const result = await response.json();
        if (!Array.isArray(result)) throw new Error('Resposta inválida');
        return result;
    }

    function renderSets(sets) {
        for (const set of sets) {
            const item = document.createElement('li');
            const link = document.createElement('a');
            link.className = 'pokemon-collection';
            link.href = detailUrl(set.id);
            link.append(text('h2', set.name));
            if (set.total_cards != null) link.append(text('p', 'Cartas: ' + set.total_cards));
            if (set.owned_cards != null) link.append(text('p', 'Possuídas: ' + set.owned_cards));
            link.append(text('p', 'Total conhecido: ' + ManualValues.formatTotal(set)));
            item.append(link);
            list.append(item);
        }
        return sets.length ? '' : 'Nenhuma coleção encontrada neste ano.';
    }

    function setImage(image, card) {
        image.hidden = true;
        image.removeAttribute('src');
        image.alt = card.name;
        try {
            const url = new URL(card.image_url, window.location.origin);
            if (card.image_url && (url.protocol === 'https:' || url.protocol === 'http:')) {
                image.src = url.href;
                image.hidden = false;
            }
        } catch (_) {
            // Uma imagem inválida não deve ocultar a carta.
        }
        image.onerror = () => { image.hidden = true; };
    }

    function renderCards() {
        list.replaceChildren();
        const query = document.getElementById('pokemon-search').value.trim().toLocaleLowerCase('pt-BR');
        visibleCards = cards.filter(card =>
            String(card.name).toLocaleLowerCase('pt-BR').includes(query) ||
            String(card.local_id).toLocaleLowerCase('pt-BR').includes(query));
        const pageCount = Math.max(1, Math.ceil(visibleCards.length / pageSize));
        page = Math.min(page, pageCount);
        document.getElementById('pokemon-page-info').textContent = `Página ${page} de ${pageCount} · ${visibleCards.length} cartas`;
        document.getElementById('pokemon-page-previous').hidden = page <= 1;
        document.getElementById('pokemon-page-next').hidden = page >= pageCount;
        for (const card of visibleCards.slice((page - 1) * pageSize, page * pageSize)) {
            const item = document.createElement('li');
            const button = document.createElement('button');
            button.type = 'button';
            button.className = 'pokemon-collection pokemon-card-button';
            if (card.image_url) {
                const image = document.createElement('img');
                image.className = 'pokemon-card-image';
                image.loading = 'lazy';
                setImage(image, card);
                button.append(image);
            }
            const detail = document.createElement('div');
            detail.className = 'pokemon-card-detail';
            detail.append(text('h2', card.name));
            detail.append(text('p', 'Número: ' + card.local_id));
            card.quantityElement = text('p', 'Quantidade: ' + card.quantity);
            detail.append(card.quantityElement);
            card.valueElement = text('p', cardValues(card));
            detail.append(card.valueElement);
            button.append(detail);
            button.addEventListener('click', () => {
                selectedId = card.id;
                document.getElementById('pokemon-zoom-error').textContent = '';
                updateZoom();
                zoom.showModal();
            });
            item.append(button);
            list.append(item);
        }
        const message = visibleCards.length ? '' : (cards.length
            ? 'Nenhuma carta encontrada para a busca.' : 'Nenhuma carta encontrada nesta coleção.');
        status.textContent = message;
        status.hidden = !message;
    }

    function cardValues(card) {
        return `Compra por unidade: ${ManualValues.formatUnit(card.purchase_price)} · Atual por unidade: ${ManualValues.formatUnit(card.current_value)}`;
    }

    async function refreshTotal() {
        const requestId = ++totalRequestId;
        const target = document.getElementById('pokemon-set-total');
        try {
            const sets = await getJson('/api/pokemon/sets?year=' + year);
            const set = sets.find(item => item.id === setId);
            if (requestId === totalRequestId) target.textContent = set ? ManualValues.formatTotal(set) : 'Indisponível';
        } catch (_) {
            if (requestId === totalRequestId) target.textContent = 'Indisponível';
        }
    }

    function updateZoom() {
        const index = visibleCards.findIndex(card => card.id === selectedId);
        const card = visibleCards[index];
        if (!card) return;
        document.getElementById('pokemon-zoom-title').textContent = `${card.name} (#${card.local_id})`;
        setImage(document.getElementById('pokemon-zoom-image'), card);
        document.getElementById('pokemon-zoom-position').textContent = `${index + 1} / ${visibleCards.length}`;
        document.getElementById('pokemon-zoom-quantity').textContent = `Quantidade: ${card.quantity}`;
        document.getElementById('pokemon-zoom-values').textContent = cardValues(card);
        document.getElementById('pokemon-previous').disabled = saving || index === 0;
        document.getElementById('pokemon-next').disabled = saving || index === visibleCards.length - 1;
        document.getElementById('pokemon-remove').disabled = saving || card.quantity <= 0;
        document.getElementById('pokemon-add').disabled = saving || card.quantity >= 2147483647;
        document.getElementById('pokemon-close').disabled = saving;
    }

    function moveZoom(offset) {
        if (saving) return;
        const index = visibleCards.findIndex(card => card.id === selectedId) + offset;
        if (index < 0 || index >= visibleCards.length) return;
        selectedId = visibleCards[index].id;
        document.getElementById('pokemon-zoom-error').textContent = '';
        updateZoom();
    }

    async function changeQuantity(delta) {
        const card = cards.find(item => item.id === selectedId);
        if (!card || saving || !Number.isInteger(card.quantity)) return;
        if (delta !== 1 && delta !== -1) return;
        if ((delta < 0 && card.quantity <= 0) || (delta > 0 && card.quantity >= 2147483647)) return;
        saving = true;
        zoom.focus();
        document.getElementById('pokemon-zoom-error').textContent = '';
        updateZoom();
        try {
            const action = delta > 0 ? 'increment' : 'decrement';
            const response = await fetch('/api/pokemon/cards/' + encodeURIComponent(card.id) + '/' + action, {
                method: 'POST',
                headers: { Accept: 'application/json' }
            });
            if (!response.ok) throw new Error('HTTP ' + response.status);
            const updated = await response.json();
            if (!Number.isInteger(updated.quantity) || updated.id !== card.id) throw new Error('Resposta inválida');
            card.quantity = updated.quantity;
            if (card.quantityElement) card.quantityElement.textContent = 'Quantidade: ' + card.quantity;
            refreshTotal();
        } catch (_) {
            document.getElementById('pokemon-zoom-error').textContent = 'Não foi possível salvar. Tente novamente.';
        } finally {
            saving = false;
            updateZoom();
        }
    }

    if (zoom) {
        document.getElementById('pokemon-search').addEventListener('input', () => { page = 1; renderCards(); });
        document.getElementById('pokemon-set-select').addEventListener('change', event => {
            if (event.target.value) window.location.href = detailUrl(event.target.value);
        });
        document.getElementById('pokemon-page-previous').addEventListener('click', () => { page--; renderCards(); });
        document.getElementById('pokemon-page-next').addEventListener('click', () => { page++; renderCards(); });
        document.getElementById('pokemon-edit-values').addEventListener('click', () => {
            const card = cards.find(item => item.id === selectedId);
            if (!card || saving) return;
            ManualValues.open('pokemon', card.id, updated => {
                card.purchase_price = updated.purchase_price;
                card.current_value = updated.current_value;
                if (card.valueElement) card.valueElement.textContent = cardValues(card);
                updateZoom();
                refreshTotal();
            });
        });
        document.getElementById('pokemon-previous').addEventListener('click', () => moveZoom(-1));
        document.getElementById('pokemon-next').addEventListener('click', () => moveZoom(1));
        document.getElementById('pokemon-remove').addEventListener('click', () => changeQuantity(-1));
        document.getElementById('pokemon-add').addEventListener('click', () => changeQuantity(1));
        document.getElementById('pokemon-close').addEventListener('click', () => zoom.close());
        zoom.addEventListener('cancel', event => { if (saving) event.preventDefault(); });
        zoom.addEventListener('keydown', event => {
            if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
                event.preventDefault();
                moveZoom(event.key === 'ArrowLeft' ? -1 : 1);
            }
        });
        let touchX = null;
        zoom.addEventListener('touchstart', event => { touchX = event.changedTouches[0].clientX; }, { passive: true });
        zoom.addEventListener('touchend', event => {
            if (touchX === null) return;
            const distance = event.changedTouches[0].clientX - touchX;
            touchX = null;
            if (Math.abs(distance) >= 60) moveZoom(distance > 0 ? -1 : 1);
        }, { passive: true });
    }

    async function load() {
        list.replaceChildren();
        if (setId) document.getElementById('pokemon-search').disabled = true;
        status.hidden = false;
        status.textContent = 'Carregando…';
        try {
            const sets = await getJson('/api/pokemon/sets?year=' + year);
            let message;
            if (setId) {
                const set = sets.find(item => item.id === setId);
                if (!set) {
                    status.textContent = 'Coleção não encontrada neste ano.';
                    return;
                }
                document.getElementById('pokemon-set-name').textContent = set.name;
                document.getElementById('pokemon-set-total').textContent = ManualValues.formatTotal(set);
                const selector = document.getElementById('pokemon-set-select');
                selector.replaceChildren();
                for (const item of sets) {
                    const option = text('option', item.name);
                    option.value = item.id;
                    option.selected = item.id === setId;
                    selector.append(option);
                }
                cards = await getJson('/api/pokemon/sets/' + encodeURIComponent(setId) + '/cards');
                document.getElementById('pokemon-search').disabled = false;
                renderCards();
                return;
            } else {
                message = renderSets(sets);
            }
            status.textContent = message;
            status.hidden = !message;
        } catch (_) {
            status.textContent = 'Não foi possível carregar os dados. ';
            const retry = text('button', 'Tentar novamente');
            retry.type = 'button';
            retry.addEventListener('click', load);
            status.append(retry);
        }
    }

    load();
})();
