globalThis.bridgeAt.module = !!globalThis.grapheneBridge;

function report() {
  if (!globalThis.grapheneBridge) {
    setTimeout(report, 20);
    return;
  }

  globalThis.grapheneBridge.ready().then(() => globalThis.grapheneBridge.emit("test:http", globalThis.bridgeAt));
}

report();
