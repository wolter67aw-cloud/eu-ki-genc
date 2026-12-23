// Kosten einer Anfrage in Millionstel US-Dollar (µ$) – daraus ergibt sich die Monatsgrenze je Abo.

function modelPrice(prices, model) {
  const name = String(model || '').toLowerCase();
  let best = null;
  for (const [prefix, price] of Object.entries(prices.models)) {
    if (name.startsWith(prefix) && (!best || prefix.length > best[0].length)) best = [prefix, price];
  }
  return best ? best[1] : prices.fallback;
}

/** Liest die Token-Zahlen aus einer Antwort (JSON oder gestreamt). Bei mehreren Angaben zählt die letzte. */
export function extractUsage(text) {
  if (!text) return null;
  const last = (re) => {
    let m;
    let value = null;
    while ((m = re.exec(text)) !== null) value = Number(m[1]);
    return value;
  };
  const input = last(/"prompt_tokens"\s*:\s*(\d+)/g);
  const output = last(/"completion_tokens"\s*:\s*(\d+)/g);
  if (input === null && output === null) return null;
  return { input: input ?? 0, output: output ?? 0 };
}

/**
 * @param route  Kennung der Route (chat, conversations, transcription, agents, models, file)
 * @param info   { model, usage, requestBytes, responseBytes, imageGeneration }
 */
export function costMicroUsd(prices, route, info) {
  const usd = (() => {
    if (route === 'models' || route === 'file' || route === 'agents') return 0;
    if (route === 'transcription') {
      return prices.flat.transcriptionRequest + (info.requestBytes / (1024 * 1024)) * prices.flat.transcriptionPerMb;
    }
    const [inPrice, outPrice] = modelPrice(prices, info.model);
    let cost;
    if (info.usage) {
      cost = (info.usage.input * inPrice + info.usage.output * outPrice) / 1e6;
    } else if (route === 'conversations') {
      cost = prices.flat.conversation;
    } else {
      // Keine Token-Zahlen in der Antwort: grob schätzen (4 Zeichen ≈ 1 Token)
      cost = ((info.requestBytes / 4) * inPrice + (info.responseBytes / 4) * outPrice) / 1e6;
    }
    if (info.imageGeneration) cost += prices.flat.imageGeneration;
    return cost;
  })();
  return Math.max(0, Math.round(usd * 1e6));
}
