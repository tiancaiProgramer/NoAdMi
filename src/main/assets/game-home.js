(() => {
    if (location.origin !== 'https://gamespace.sec.miui.com' ||
        !['/', '/gamespace'].includes(location.pathname) ||
        document.getElementById('noadmi-game-home')) return;

    // Keep the domestic page, including its own acceleration button and click handler.
    // Picked games have a locally served icon. The other carousel rows are promotions.
    const game = ".slide-container:has(>img.slide-img-container[aria-label][src^='http://localhost/'])";
    const promo = ".slide-container:has(>.slide-img-container):not(:has(img[aria-label],img[src^='http://localhost/']))";
    const rail = 'div.overflow-hidden:has(>.slide-container)';
    const style = document.createElement('style');
    style.id = 'noadmi-game-home';
    style.textContent = `
        #app ${rail} > ${promo},
        #app div:has(>button.bg-gradient-to-r) > button.gradient-bg,
        #app .banner-bg:has(img[alt='poster']):has(video),
        #app .game-box-pagination:has(>.game-container),
        #app ${rail} + div.absolute.h-screen:has(>div[class~='rounded-[20px]']>span),
        #app div:has(>.text-bg img[alt='text_bg'],>.text-bg img[src*='text_bg.png']):has(>.get-width):has(>.mask) {
            display: none !important;
        }
        #app div:has(>button.bg-gradient-to-r):has(>button.gradient-bg) {
            justify-content: flex-end;
        }
    `;
    document.head.appendChild(style);
    if (!style.sheet?.cssRules.length) return;

    // The page pans by array index, including hidden rows. Only intercept a mixed
    // carousel. A swipe selects the adjacent local row via its original selection
    // handler. Taps, the launch button and other parts of the page stay native.
    let swipe;
    window.addEventListener('pointerdown', event => {
        if (!event.isPrimary) return;
        swipe = null;
        const list = event.target.closest('#app ' + rail);
        if (!list || !list.querySelector(':scope > ' + game) || !list.querySelector(':scope > ' + promo)) return;
        event.stopPropagation();
        swipe = { list, id: event.pointerId, x: event.clientX, y: event.clientY };
    }, true);
    window.addEventListener('pointerup', event => {
        if (!swipe || swipe.id !== event.pointerId) return;
        const { list, x, y } = swipe;
        swipe = null;
        const dy = event.clientY - y;
        if (!list.isConnected || Math.abs(dy) < 24 || Math.abs(dy) < Math.abs(event.clientX - x)) return;
        const games = list.querySelectorAll(':scope > ' + game);
        const selected = Array.from(games).findIndex(row =>
            row.querySelector('img.slide-img-container').style.opacity === '1');
        if (selected < 0) return;
        const next = games[selected + Math.sign(dy)];
        if (next) next.click();
    }, true);
    window.addEventListener('pointercancel', () => { swipe = null; }, true);
})();
