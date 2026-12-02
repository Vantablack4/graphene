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
    const split = [];
    let queued = false;
    globalThis.__graphenePixelText = true;

    const zoom = () => (globalThis.grapheneSurface && globalThis.grapheneSurface.zoom) || 1;
    const ratio = () => globalThis.devicePixelRatio || 1;

    function restore() {
        for (const { text, pieces } of split.splice(0)) {
            const parent = pieces[0].parentNode;
            if (parent && pieces.every((piece) => piece.parentNode === parent)) {
                parent.insertBefore(text, pieces[0]);
                pieces.forEach((piece) => piece.remove());
            }
        }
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
    function away(rect) {
        const left = rect.left * ratio();
        const distance = Math.floor(left + 0.02) - left;
        return Math.abs(distance) < 0.02 ? 0 : distance;
    }

    function rectsOf(text) {
        const range = document.createRange();
        range.selectNodeContents(text);
        return Array.from(range.getClientRects()).filter((rect) => rect.width);
    }

    function off(text) {
        const rects = rectsOf(text);
        return rects.length ? away(rects[0]) : 0;
    }

    function set(element, name, value) {
        const before = moved.get(element) || {};
        if (!(name in before)) {
            before[name] = element.style[name];
        }
        moved.set(element, before);
        element.style[name] = value;
    }

    // An indent and the same amount of end padding move the letters by exactly that much however the text is aligned,
    // and a box that hugs its text keeps its size. A box of fixed content width would grow: it gets the indent alone,
    // of which centred text takes only half.
    function move(run, scale) {
        const css = run.distance / scale;
        if (run.inline) {
            if (run.position === "static") {
                set(run.node, "position", "relative");
                set(run.node, "left", css + "px");
            }
            return;
        }
        const width = run.node.getBoundingClientRect().width;
        set(run.node, "textIndent", (run.indent + css) + "px");
        set(run.node, "paddingRight", (run.end - css) + "px");
        if (Math.abs(run.node.getBoundingClientRect().width - width) > 0.01) {
            run.node.style.paddingRight = moved.get(run.node).paddingRight;
            if (off(run.text)) {
                set(run.node, "textIndent", (run.indent + css * 2) + "px");
            }
        }
    }

    // Every line of wrapped, centred text has a start of its own: each line that is off gets its own offset.
    function lines(text, scale) {
        const value = text.nodeValue;
        const range = document.createRange();
        const parts = [];
        for (let index = 0; index < value.length; index++) {
            range.setStart(text, index);
            range.setEnd(text, index + 1);
            const rect = Array.from(range.getClientRects()).find((each) => each.width);
            const last = parts[parts.length - 1];
            if (rect && (!last || Math.abs(rect.top - last.top) > 1)) {
                parts.push({ start: last ? index : 0, top: rect.top, distance: away(rect) });
            }
        }
        if (parts.length < 2) {
            return;
        }
        const pieces = parts.map((part, index) => {
            const letters = document.createTextNode(value.slice(part.start, index + 1 < parts.length ? parts[index + 1].start : value.length));
            if (!part.distance) {
                return letters;
            }
            const line = document.createElement("graphene-line");
            line.style.cssText = "display: inline; position: relative; left: " + part.distance / scale + "px";
            line.appendChild(letters);
            return line;
        });
        text.replaceWith(...pieces);
        split.push({ text, pieces });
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
                const rects = text ? rectsOf(text) : [];
                if (rects.some(away)) {
                    const style = getComputedStyle(node);
                    runs.push({ node, text, inline: style.display === "inline", position: style.position,
                        lines: rects.length, indent: parseFloat(style.textIndent) || 0, end: parseFloat(style.paddingRight) || 0 });
                }
            }
            const scale = zoom() * ratio();
            for (const run of runs) {
                // An element moved before this one may have moved it too.
                run.distance = off(run.text);
                if (run.distance) {
                    move(run, scale);
                }
            }
            for (const run of runs) {
                if (run.lines > 1 && rectsOf(run.text).some(away)) {
                    lines(run.text, scale);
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
