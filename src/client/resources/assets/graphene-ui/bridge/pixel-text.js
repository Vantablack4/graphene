// Pixel text: on a page whose <html> carries data-graphene-pixel-text, every run of text starts on a whole device
// pixel, so a pixel font keeps hard edges where a layout would centre it on half a pixel. Only the letters move
// (text-indent, or a relative offset for an inline element): no box, background or element changes place or size.
// It runs with the bridge at the start of the document, where there may be no <html> yet.
(() => {
    "use strict";
    if (globalThis.__graphenePixelText) {
        return;
    }
    const ATTRIBUTE = "data-graphene-pixel-text";
    const SKIP = new Set(["SCRIPT", "STYLE", "TEXTAREA", "INPUT", "SELECT", "OPTION", "TITLE"]);
    const moved = new Map();
    let queued = false;
    globalThis.__graphenePixelText = true;

    const zoom = () => (globalThis.grapheneSurface && globalThis.grapheneSurface.zoom) || 1;
    const ratio = () => globalThis.devicePixelRatio || 1;

    function restore() {
        for (const [element, before] of moved) {
            for (const name of Object.keys(before)) {
                element.style[name] = before[name];
            }
        }
        moved.clear();
    }

    function textOf(element) {
        for (const child of element.childNodes) {
            if (child.nodeType === Node.TEXT_NODE && child.nodeValue.trim()) {
                return child;
            }
        }
        return null;
    }

    // Client rects are in device pixels divided by devicePixelRatio; the root zoom is already part of them.
    function off(text) {
        const range = document.createRange();
        range.selectNodeContents(text);
        const rects = range.getClientRects();
        if (!rects.length || !rects[0].width) {
            return 0;
        }
        const left = rects[0].left * ratio();
        const distance = Math.floor(left + 0.02) - left;
        return Math.abs(distance) < 0.02 ? 0 : distance;
    }

    function set(element, name, value) {
        const before = moved.get(element) || {};
        if (!(name in before)) {
            before[name] = element.style[name];
        }
        moved.set(element, before);
        element.style[name] = value;
    }

    function pass() {
        queued = false;
        observer.disconnect();
        restore();
        const asked = document.documentElement && document.documentElement.hasAttribute(ATTRIBUTE);
        if (asked && document.body) {
            const runs = [];
            const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_ELEMENT, {
                acceptNode: (node) => SKIP.has(node.tagName) || node.namespaceURI !== "http://www.w3.org/1999/xhtml"
                    ? NodeFilter.FILTER_REJECT : NodeFilter.FILTER_ACCEPT
            });
            for (let node = walker.nextNode(); node; node = walker.nextNode()) {
                const text = textOf(node);
                const distance = text ? off(text) : 0;
                if (distance) {
                    const style = getComputedStyle(node);
                    runs.push({ node, text, distance, inline: style.display === "inline", position: style.position,
                        indent: parseFloat(style.textIndent) || 0 });
                }
            }
            const scale = zoom() * ratio();
            for (const run of runs) {
                run.css = run.distance / scale;
                if (run.inline && run.position === "static") {
                    set(run.node, "position", "relative");
                    set(run.node, "left", run.css + "px");
                } else if (!run.inline) {
                    set(run.node, "textIndent", (run.indent + run.css) + "px");
                }
            }
            // Centred text takes only half of an indent: give it what is still missing.
            for (const run of runs.filter((each) => !each.inline)) {
                if (off(run.text)) {
                    set(run.node, "textIndent", (run.indent + run.css * 2) + "px");
                }
            }
        }
        if (!asked && document.readyState !== "loading") {
            // Not a pixel text page: wake only if it starts to ask.
            observer.observe(document.documentElement, { attributes: true, attributeFilter: [ATTRIBUTE] });
            return;
        }
        observer.observe(document, {
            subtree: true, childList: true, characterData: true, attributes: true,
            attributeFilter: ["class", "style", "hidden", "data-graphene-pixel-text"]
        });
    }

    function queue() {
        if (!queued) {
            queued = true;
            requestAnimationFrame(pass);
        }
    }

    const observer = new MutationObserver(queue);
    globalThis.addEventListener("resize", queue);
    globalThis.addEventListener("graphene:surface", queue);
    document.addEventListener("readystatechange", queue);
    if (document.fonts && document.fonts.ready) {
        document.fonts.ready.then(queue);
        document.fonts.addEventListener("loadingdone", queue);
    }
    pass();
})();
