/**
 * AWS Lambda - Playwright 뉴스레터 구독 자동 해지 엔진
 */

const chromium = require('@sparticuz/chromium');
const { chromium: playwright } = require('playwright-core');

const USER_AGENT =
    'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/119.0.0.0 Safari/537.36';

const BLOCKED_RESOURCE_TYPES = ['image', 'font', 'media'];

const RENDER_WAIT_TIMEOUT_MS = 20000;
const UNSUBSCRIBE_TIMEOUT_MS = 20000;
const NAVIGATION_TIMEOUT_MS = 60000;
const POLLING_INTERVAL_MS = 500;

exports.handler = async (event) => {
    const startTime = Date.now();
    console.log('🚀 [START] Lambda 실행 시작');

    const logMemory = (tag = 'Status') => {
        const used = process.memoryUsage();
        console.log(
            `📊 [MEMORY ${tag}]: rss=${Math.round(
                used.rss / 1024 / 1024,
            )}MB, heapUsed=${Math.round(used.heapUsed / 1024 / 1024)}MB`,
        );
    };

    logMemory('Initial');

    const body = typeof event.body === 'string' ? JSON.parse(event.body) : event;
    let { url, patterns } = body;

    if (!url) {
        console.error('❌ [ERROR] 해지 URL이 누락되었습니다.');
        return {
            success: false,
            statusCode: 400,
            message: '해지 URL이 누락되었습니다.',
        };
    }

    if (!url.startsWith('http://') && !url.startsWith('https://')) {
        url = 'https://' + url;
    }

    const regex = {
        unsubscribe: new RegExp(
            patterns?.unsubscribe ||
            'unsubscribe|구독.?취소|수신.?거부|해지|cancel|confirm|yes',
            'i',
        ),
        success: new RegExp(
            patterns?.success ||
            'unsubscribed|canceled|cancelled|successfully|취소.?완료|처리.?완료|해지.?완료|거부.?완료|취소.?되었습니다|해지.?되었습니다|성공|완료',
            'i',
        ),
        alreadyUnsubscribed: new RegExp(
            patterns?.alreadyUnsubscribed ||
            'already.?unsubscribed|not.?subscribed|no.?longer.?subscribed|이미.?구독.?취소|이미.?취소|이미.?수신.?거부|구독.?취소.?되었습니다|해지.?되었습니다|메일러가.?없어요',
            'i',
        ),
        error: new RegExp(patterns?.error || 'error|failed|실패|오류', 'i'),
    };

    console.log('[PATTERN]', {
        unsubscribe: regex.unsubscribe.source,
        alreadyUnsubscribed: regex.alreadyUnsubscribed.source,
        success: regex.success.source,
    });

    const options = { url, regex, startTime, logMemory };
    const firstResult = await runAttempt(options, true);
    if (firstResult) return firstResult;

    console.warn('[NAVIGATION RETRY] 새 브라우저로 설정 페이지 접속을 한 번 재시도합니다.');
    return runAttempt(options, false);
};

function isBreakfastSettingsUrl(url) {
    const target = new URL(url);
    return target.origin === 'https://aibreakfast.beehiiv.com'
        && /^\/subscribe\/[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}\/(?:preferences|manage)\/?$/i.test(target.pathname);
}

async function runAttempt({ url, regex, startTime, logMemory }, allowNavigationRetry) {
    let browser = null;
    let page = null;
    let stage = 'launch';
    let cleaningUp = false;
    const lifecycle = { pageCrashed: false, pageClosed: false, contextClosed: false, browserDisconnected: false };
    const recordEvent = (event) => {
        if (cleaningUp) return;
        lifecycle[event] = true;
        console.warn('[BROWSER EVENT]', { event, stage, elapsedMs: Date.now() - startTime });
    };
    try {
        console.log('🌐 [STEP 1] 브라우저 실행 준비 중...');

        browser = await playwright.launch({
            args: [...chromium.args, '--disable-gpu', '--disable-dev-shm-usage'],
            executablePath: await chromium.executablePath(),
            headless: true,
        });

        console.log('✅ [STEP 1] 브라우저 실행 완료');
        logMemory('BrowserUp');

        browser.on('disconnected', () => recordEvent('browserDisconnected'));
        stage = 'create-context';
        const context = await browser.newContext({
            userAgent: USER_AGENT,
            viewport: { width: 1280, height: 720 },
            extraHTTPHeaders: {
                'Accept-Language': 'ko-KR,ko;q=0.9,en-US;q=0.8,en;q=0.7',
                Referer: 'https://www.google.com/',
            },
            locale: 'ko-KR',
            timezoneId: 'Asia/Seoul',
        });

        context.on('close', () => recordEvent('contextClosed'));
        await context.route('**/*', async (route) => {
            try {
                const type = route.request().resourceType();
                if (BLOCKED_RESOURCE_TYPES.includes(type)) {
                    await route.abort();
                } else {
                    await route.continue();
                }
            } catch {
                try {
                    await route.continue();
                } catch {}
            }
        });

        stage = 'create-page';
        page = await context.newPage();
        page.on('crash', () => recordEvent('pageCrashed'));
        page.on('close', () => recordEvent('pageClosed'));

        let clicked = false;
        let confirmedResult;

        const completed = (method, match) => {
            console.log('[RESULT]', { method, match });
            return { success: true, statusCode: 200, method, message: '구독 해지 상태를 확인했습니다.' };
        };

        page.on('dialog', async (dialog) => {
            try {
                // 확인 질문은 해지가 완료됐다는 증거가 아니다.
                if (dialog.type() === 'alert') {
                    const text = dialog.message();
                    const already = text.match(regex.alreadyUnsubscribed);
                    const success = clicked && text.match(regex.success);
                    if (!regex.error.test(text) && (already || success)) {
                        confirmedResult = completed(already ? 'ALREADY_UNSUBSCRIBED' : 'SCREEN_TEXT_MATCH', (already || success)[0]);
                    }
                }
                if (clicked || dialog.type() === 'alert') await dialog.accept();
                else await dialog.dismiss();
            } catch {
                console.warn('[DIALOG] 대화상자가 닫혔습니다.');
            }
        });

        page.on('response', async (response) => {
            const request = response.request();
            if (!clicked || !response.ok() || !['xhr', 'fetch'].includes(request.resourceType())
                || !['POST', 'PATCH', 'PUT', 'DELETE'].includes(request.method())) return;
            const endpoint = new URL(response.url());
            if (endpoint.origin !== new URL(page.url()).origin || !/unsubscribe/i.test(endpoint.pathname)) return;
            const payload = await response.json().catch(() => null);
            if (payload?.unsubscribed === true) {
                confirmedResult = completed('NETWORK_CONFIRMATION', 'unsubscribed=true');
            }
        });

        stage = 'navigate';
        const response = await page.goto(url, {
            waitUntil: 'domcontentloaded',
            timeout: NAVIGATION_TIMEOUT_MS,
        });
        if ([404, 410].includes(response?.status())) {
            return { success: false, statusCode: response.status(), message: '해지 페이지가 존재하지 않거나 만료되었습니다.' };
        }

        if (isBreakfastSettingsUrl(page.url())) {
            const label = 'Unsubscribe from all communications';
            const successText = /you['’]ve been fully unsubscribed\./i;
            const toast = page.getByText(successText).filter({ visible: true });
            const initial = page.getByRole('button', { name: label, exact: true });
            const already = page.getByText(regex.alreadyUnsubscribed).filter({ visible: true });
            await initial.or(already).first().waitFor({ timeout: RENDER_WAIT_TIMEOUT_MS });
            if (!await initial.isVisible() && await already.first().isVisible()) {
                return completed('ALREADY_UNSUBSCRIBED', '이미 해지된 상태 문구');
            }
            stage = 'click-unsubscribe';
            await initial.click({ timeout: RENDER_WAIT_TIMEOUT_MS });

            stage = 'confirm-unsubscribe';
            const dialog = page.locator('form').filter({
                has: page.getByRole('heading', { name: 'Account actions', exact: true }),
            });
            await dialog.getByRole('button', { name: label, exact: true }).click({ timeout: RENDER_WAIT_TIMEOUT_MS });
            console.log('[CONFIRM] AI Breakfast 해지 확인 버튼을 눌렀습니다.');

            stage = 'verify-unsubscribe';
            await toast.first().waitFor({ state: 'visible', timeout: UNSUBSCRIBE_TIMEOUT_MS });
            return completed('SCREEN_TEXT_MATCH', "You've been fully unsubscribed.");
        }

        stage = 'find-unsubscribe';
        const selector = 'button, a, [role="button"], input[type="button"], input[type="submit"]';
        let deadline = Date.now() + RENDER_WAIT_TIMEOUT_MS;
        while (true) {
            const finalCheck = Date.now() >= deadline;
            let button;
            let buttonFrame;
            try {
                for (const frame of page.frames()) {
                    try {
                        const text = await frame.evaluate((selector) => {
                            if (!document.body) return '';
                            const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
                            const parts = [];
                            while (walker.nextNode()) {
                                const node = walker.currentNode;
                                const parent = node.parentElement;
                                if (!parent || parent.closest(selector + ',script,style,noscript,textarea,select')) continue;
                                const range = document.createRange();
                                range.selectNodeContents(node);
                                if (range.getClientRects().length && getComputedStyle(parent).visibility === 'visible') {
                                    parts.push(node.textContent);
                                }
                            }
                            return parts.join(' ').replace(/\s+/g, ' ').trim();
                        }, selector);
                        const already = text.match(regex.alreadyUnsubscribed);
                        if (already && !regex.error.test(text)) return completed('ALREADY_UNSUBSCRIBED', already[0]);
                        const success = clicked && text.match(regex.success);
                        if (success && !regex.error.test(text)) return completed('SCREEN_TEXT_MATCH', success[0]);
                        if (finalCheck) {
                            console.log('[FINAL CHECK]', { mainFrame: frame === page.mainFrame(), textLength: text.length, clicked });
                        }
                        if (button || clicked || finalCheck) continue;
                        const handle = await frame.evaluateHandle(({ selector, pattern }) => {
                            const unsubscribe = new RegExp(pattern, 'i');
                            for (const el of document.querySelectorAll(selector)) {
                                const label = [el.innerText, el.value, el.getAttribute('aria-label'), el.title].filter(Boolean).join(' ');
                                if (el.getClientRects().length && getComputedStyle(el).visibility === 'visible'
                                    && !el.matches(':disabled,[aria-disabled="true"]')
                                    && !/resubscribe|re-subscribe|subscribe again|다시.?구독|재구독/i.test(label)
                                    && unsubscribe.test(label)) return el;
                            }
                            return null;
                        }, { selector, pattern: regex.unsubscribe.source });
                        button = handle.asElement();
                        if (button) buttonFrame = frame;
                        else await handle.dispose();
                    } catch (error) {
                        if (!frame.isDetached() && !/Execution context was destroyed/i.test(error.message)) throw error;
                    }
                }
                if (confirmedResult) return confirmedResult;
                if (finalCheck) break;
                if (button && !buttonFrame.isDetached()) {
                    stage = 'click-unsubscribe';
                    clicked = true;
                    try {
                        await button.click({ timeout: Math.max(1, deadline - Date.now()) });
                    } catch (error) {
                        if (!buttonFrame.isDetached() && !/not attached to the DOM/i.test(error.message)) throw error;
                        // 클릭 도중 대상이 사라지면 중복 클릭 없이 결과 화면을 확인한다.
                    }
                    stage = 'verify-unsubscribe';
                    deadline = Date.now() + UNSUBSCRIBE_TIMEOUT_MS;
                }
            } finally {
                if (button) await button.dispose().catch(() => {});
            }
            await page.waitForTimeout(POLLING_INTERVAL_MS);
        }

        return {
            success: false,
            statusCode: 404,
            message: clicked ? '클릭 후 해지 완료를 확인하지 못했습니다.' : '해지 가능한 화면을 확인하지 못했습니다.',
        };
    } catch (error) {
        // Playwright 오류 원문과 호출 스택에는 개인 구독 URL이 포함될 수 있다.
        const detail = String(error?.message ?? '');
        const reason = detail.includes('Target page, context or browser has been closed')
            ? 'TARGET_CLOSED'
            : error?.name === 'TimeoutError' ? 'TIMEOUT' : detail.match(/net::ERR_[A-Z_]+/)?.[0] ?? 'RUNTIME_ERROR';
        console.error('[CRITICAL]', {
            stage, reason, ...lifecycle,
            pageIsClosed: page?.isClosed() ?? null,
            browserIsConnected: browser?.isConnected() ?? null,
        });
        const navigationTargetLost = reason === 'TARGET_CLOSED' || lifecycle.pageCrashed
            || page?.isClosed() || browser?.isConnected() === false;
        if (allowNavigationRetry && stage === 'navigate' && navigationTargetLost && isBreakfastSettingsUrl(url)) {
            return null;
        }
        return {
            success: false,
            statusCode: 500,
            message: `람다 런타임 오류 (${stage}, ${reason})`,
        };
    } finally {
        cleaningUp = true;
        const duration = Date.now() - startTime;
        console.log(`🏁 [FINISH] 실행 종료 (소요 시간: ${duration}ms)`);
        logMemory('Finished');

        if (browser) {
            await browser.close().catch(() => {});
        }
    }
}
