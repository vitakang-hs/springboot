/**
 * 관리자 설정 (/settings).
 *
 * 왼쪽에서 그룹을 고르면 그 그룹의 항목이 오른쪽 폼에 나오고, 저장은 그룹 단위로 한 번에 한다.
 * 선택한 그룹은 URL(?group=)에 유지해 새로고침해도 같은 화면이 열린다.
 */
(function () {
    const { el, api } = BoardPage;
    const form = document.getElementById('settingsForm');
    const fields = document.getElementById('settingFields');
    const saveBtn = document.getElementById('saveBtn');

    let groups = [];
    let current = null;

    init().catch(err => Modal.alert(err.message, { type: 'error' }));

    async function init() {
        const me = await BoardPage.init();
        if (!me) return;
        if (me.role !== 'ADMIN') {
            window.location.href = '/main';
            return;
        }

        form.addEventListener('submit', save);
        form.addEventListener('input', updateSaveButton);
        window.addEventListener('beforeunload', e => { if (isDirty()) e.preventDefault(); });

        groups = await api('/api/admin/configs');
        select(new URLSearchParams(window.location.search).get('group'));
        document.getElementById('settingsLayout').hidden = false;
    }

    function select(groupCode) {
        current = groups.find(group => group.groupCode === groupCode) || groups[0];
        if (!current) return;
        history.replaceState(null, '', `/settings?group=${encodeURIComponent(current.groupCode)}`);
        renderMenu();
        fields.replaceChildren(...current.items.map(renderField));
        updateSaveButton();
    }

    function renderMenu() {
        document.getElementById('groupMenu').replaceChildren(...groups.map(group => {
            const button = el('button', 'settings-group', group.label);
            button.type = 'button';
            button.setAttribute('aria-current', String(group === current));
            button.addEventListener('click', () => requestSelect(group.groupCode));
            return button;
        }));
    }

    function requestSelect(groupCode) {
        if (groupCode === current.groupCode) return;
        if (!isDirty()) {
            select(groupCode);
            return;
        }
        Modal.confirm('저장하지 않은 변경이 사라집니다. 이동하시겠습니까?', () => select(groupCode));
    }

    function renderField(item) {
        const wrap = el('div', 'settings-field');
        const label = el('label', null, item.label);
        label.htmlFor = item.configKey;

        const input = el('input', 'post-form-input');
        input.type = 'text';
        input.id = item.configKey;
        input.name = item.configKey;
        input.value = item.value;
        input.maxLength = 255;
        input.autocomplete = 'off';

        const hint = el('p', 'settings-hint', item.hint);
        hint.id = `${item.configKey}-hint`;
        input.setAttribute('aria-describedby', hint.id);

        wrap.append(label, input, hint);
        return wrap;
    }

    function inputValues() {
        return Object.fromEntries(new FormData(form));
    }

    function isDirty() {
        if (!current) return false;
        const values = inputValues();
        return current.items.some(item => values[item.configKey] !== item.value);
    }

    function updateSaveButton() {
        saveBtn.disabled = !isDirty();
    }

    async function save(e) {
        e.preventDefault();
        if (!isDirty()) return;

        saveBtn.disabled = true;
        try {
            await api(`/api/admin/configs/${encodeURIComponent(current.groupCode)}`, {
                method: 'PUT',
                body: JSON.stringify({ values: inputValues() })
            });
            // 서버가 값을 정리해 저장하므로(공백/중복 제거, 정렬) 저장된 값을 다시 받아 보여준다
            groups = await api('/api/admin/configs');
            select(current.groupCode);
            Modal.alert('저장되었습니다.', { type: 'success' });
        } catch (err) {
            Modal.alert(err.message, { type: 'error' });
            updateSaveButton();
        }
    }
})();
