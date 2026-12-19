(function () {
    const form = document.getElementById('loginForm');
    if (!form) return;

    // 로그인 성공 후 이동할 메인 페이지 경로.
    const MAIN_PAGE_PATH = '/main';

    // 이미 로그인된 상태(Refresh Token이 아직 유효함)라면, 로그인 폼을 보여줄 필요 없이
    // 바로 메인으로 보낸다. 새 탭이나 새로고침으로 인해 window.__accessToken은 비어있을 수
    // 있으므로, 토큰 재발급(tryReissue)으로 실제 로그인 여부를 확인한다.
    redirectIfAlreadyLoggedIn().catch(err => console.error(err));

    async function redirectIfAlreadyLoggedIn() {
        const reissued = await tryReissue();
        if (reissued) {
            window.location.href = MAIN_PAGE_PATH;
        }
        // 실패하면(로그인 안 된 상태) 아무 동작도 하지 않고 로그인 폼을 그대로 보여준다.
    }

    // 구글 로그인 중 계정이 잠겨 있어 돌아온 경우 (OAuth2LoginSuccessHandler)
    if (new URLSearchParams(window.location.search).get('loginError') === 'locked') {
        history.replaceState(null, '', '/');
        Modal.alert('로그인 실패 횟수를 초과하여 계정이 잠겨 있습니다. 잠시 후 다시 시도해 주세요.', { type: 'error' });
    }

    const usernameInput = document.getElementById('username');
    const passwordInput = document.getElementById('password');
    const submitBtn = form.querySelector('.btn-primary');

    form.addEventListener('submit', async function (e) {
        e.preventDefault();

        const username = usernameInput.value.trim();
        const password = passwordInput.value;

        if (!username || !password) {
            Modal.alert('아이디와 비밀번호를 입력해 주세요.');
            return;
        }

        submitBtn.disabled = true;
        submitBtn.textContent = '로그인 중...';

        try {
            const response = await fetch('/api/auth/login', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                credentials: 'include', // Refresh Token이 담긴 쿠키를 주고받기 위해 필요
                body: JSON.stringify({ username, password })
            });
            const result = await response.json();

            if (!response.ok || !result.success) {
                throw new Error(result.message || '로그인 중 오류가 발생했습니다.');
            }

            // Access Token은 메모리에만 보관한다 (Refresh Token처럼 쿠키로 저장하지 않음).
            window.__accessToken = result.data.accessToken;

            window.location.href = MAIN_PAGE_PATH;
        } catch (err) {
            Modal.alert(err.message || '로그인 중 오류가 발생했습니다.');
        } finally {
            submitBtn.disabled = false;
            submitBtn.textContent = '로그인';
        }
    });

    document.querySelectorAll('.btn-social').forEach(btn => {
        btn.addEventListener('click', function () {
            const provider = btn.dataset.provider;

            if (provider === 'google') {
                // Spring Security OAuth2 Client 표준 진입점.
                // application-local.yml의 registration: google 설정과 매칭된다.
                window.location.href = '/oauth2/authorization/google';
                return;
            }

            // 현재는 구글만 지원한다. 다른 소셜 로그인 제공자(카카오 등)를 추가할 때 이 위치에서 분기한다.
            console.log('social login click (not implemented yet):', provider);
        });
    });
})();