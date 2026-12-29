(() => {
    'use strict';

    // Os totais chegam como string decimal exata; não arredondar via Number.
    function formatTotal(total) {
        const exact = total && total.total_value_exact;
        if (typeof exact !== 'string' || !/^\d+\.\d{2}$/.test(exact)) return 'Indisponível';
        const [units, cents] = exact.split('.');
        const amount = new Intl.NumberFormat('pt-BR').format(BigInt(units));
        const missing = Number(total.unpriced_quantity);
        if (!Number.isSafeInteger(missing) || missing < 0) return 'Indisponível';
        return `R$ ${amount},${cents}` + (missing ? ` (${missing} sem valor atual)` : '');
    }

    function formatUnit(value) {
        if (value === null || value === undefined) return 'Não informado';
        if (typeof value !== 'number' || !Number.isFinite(value) || value < 0) return 'Indisponível';
        return new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }).format(value);
    }

    function inputValue(value) {
        return value == null ? '' : Number(value).toFixed(2).replace('.', ',');
    }

    function parseInput(value) {
        const raw = value.trim();
        if (!raw) return null;
        if (!/^\d{1,9}([,.]\d{1,12})?$/.test(raw)) {
            throw new Error('Informe um valor entre 0 e 999999999,99.');
        }
        const normalized = raw.replace(',', '.');
        const [units, fraction = ''] = normalized.split('.');
        if (BigInt(units) === 999999999n && fraction.padEnd(12, '0') > '990000000000') {
            throw new Error('O valor máximo é 999999999,99.');
        }
        return normalized;
    }

    const dialog = document.createElement('dialog');
    dialog.className = 'manual-values-dialog';
    dialog.setAttribute('aria-labelledby', 'manual-values-title');
    dialog.innerHTML = `
        <form>
            <h2 id="manual-values-title">Valores manuais</h2>
            <p id="manual-values-card"></p>
            <p>Valores unitários compartilhados por todas as cópias desta carta. Deixe vazio para não informar.</p>
            <label for="manual-purchase">Preço de compra por unidade (R$)</label>
            <input id="manual-purchase" inputmode="decimal" autocomplete="off">
            <label for="manual-current">Valor atual por unidade (R$)</label>
            <input id="manual-current" inputmode="decimal" autocomplete="off">
            <p class="manual-values-error" role="alert"></p>
            <div class="manual-values-actions">
                <button type="submit">Salvar</button>
                <button type="button" class="manual-values-close">Cancelar</button>
            </div>
        </form>`;
    document.body.append(dialog);
    const form = dialog.querySelector('form');
    const purchase = dialog.querySelector('#manual-purchase');
    const current = dialog.querySelector('#manual-current');
    const error = dialog.querySelector('.manual-values-error');
    const save = form.querySelector('[type=submit]');
    const cancel = dialog.querySelector('.manual-values-close');
    let active = null;
    let busy = false;
    let opening = false;
    cancel.addEventListener('click', () => { if (!busy) dialog.close(); });
    dialog.addEventListener('cancel', event => { if (busy) event.preventDefault(); });
    form.addEventListener('submit', async event => {
        event.preventDefault();
        if (busy || !active) return;
        try {
            const payload = {};
            const fields = { purchase_price: purchase.value, current_value: current.value };
            for (const key of Object.keys(fields)) {
                if (fields[key] !== active.initial[key]) payload[key] = parseInput(fields[key]);
            }
            if (!Object.keys(payload).length) { dialog.close(); return; }
            busy = true;
            save.disabled = true;
            cancel.disabled = true;
            error.textContent = '';
            const response = await fetch(active.url, {
                method: active.method,
                headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
                body: JSON.stringify(payload)
            });
            const body = await response.json();
            if (!response.ok) throw new Error(body.message || 'Não foi possível salvar.');
            dialog.close();
            if (active.onSaved) active.onSaved(body);
        } catch (exception) {
            error.textContent = exception.message || 'Não foi possível salvar. Tente novamente.';
        } finally {
            busy = false;
            save.disabled = false;
            cancel.disabled = false;
        }
    });

    async function openValues(game, id, onSaved) {
        if (busy || opening || dialog.open || !['pokemon', 'yugioh'].includes(game)) return;
        const url = game === 'pokemon' ? '/api/pokemon/cards/' + encodeURIComponent(id) : '/api/cards/' + encodeURIComponent(id);
        opening = true;
        try {
            const response = await fetch(url, { headers: { Accept: 'application/json' } });
            if (!response.ok) throw new Error('Não foi possível carregar os valores.');
            const card = await response.json();
            purchase.value = inputValue(card.purchase_price);
            current.value = inputValue(card.current_value);
            active = {
                url, method: game === 'pokemon' ? 'PATCH' : 'PUT', onSaved,
                initial: { purchase_price: purchase.value, current_value: current.value }
            };
            dialog.querySelector('#manual-values-card').textContent = card.name;
            error.textContent = '';
            dialog.showModal();
        } catch (_) {
            alert('Não foi possível carregar os valores. Tente novamente.');
        } finally {
            opening = false;
        }
    }

    window.ManualValues = { formatTotal, formatUnit, open: openValues };
})();
