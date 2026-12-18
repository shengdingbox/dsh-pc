(function (global) {
  'use strict';

  // 端口自 shared/commonMain：RawSessionEvent 归一化、FailureDetails、ToolImages 与
  // ConversationProjection 的展示语义（流式文本/思考、工具调用、状态行、历史合并）。

  function normalizeEpoch(value) {
    const number = Number(value);
    if (!Number.isFinite(number)) return Date.now() / 1000;
    return number > 10000000000 ? number / 1000 : number;
  }

  function stringValue(value) {
    return typeof value === 'string' ? value : null;
  }

  function intValue(value) {
    return typeof value === 'number' && Number.isFinite(value) ? Math.trunc(value) : null;
  }

  function failureText(value) {
    if (typeof value === 'string') return value.trim() ? value : null;
    if (!value || typeof value !== 'object') return null;
    let message = null;
    for (const key of ['message', 'reason', 'code', 'name']) {
      const candidate = value[key];
      if (typeof candidate === 'string' && candidate.trim()) {
        message = candidate;
        break;
      }
    }
    if (!message) return null;
    const facts = [];
    if (typeof value.code === 'string' && value.code && value.code !== message) facts.push(value.code);
    if (typeof value.status === 'number' && Number.isFinite(value.status)) facts.push(`HTTP ${Math.trunc(value.status)}`);
    return facts.length ? `${message} (${facts.join(' · ')})` : message;
  }

  function readImageAttachment(attachment) {
    if (!attachment || typeof attachment !== 'object') return null;
    const attachmentId = stringValue(attachment.attachmentId);
    const mediaType = stringValue(attachment.mediaType);
    const bytes = intValue(attachment.bytes);
    const width = intValue(attachment.width);
    const height = intValue(attachment.height);
    if (!attachmentId || !mediaType || !bytes || !width || !height) return null;
    return {
      attachmentId,
      mediaType,
      bytes,
      width,
      height,
      name: stringValue(attachment.name),
    };
  }

  function imageBlocks(content) {
    if (!Array.isArray(content)) return [];
    const images = [];
    for (const block of content) {
      if (!block || block.type !== 'image') continue;
      const image = readImageAttachment(block.attachment);
      if (image) images.push(image);
    }
    return images;
  }

  function textBlocks(content) {
    if (!Array.isArray(content)) return '';
    return content
      .filter((block) => block && block.type === 'text')
      .map((block) => (typeof block.text === 'string' ? block.text : ''))
      .join('');
  }

  function fileBlocks(content) {
    if (!Array.isArray(content)) return [];
    const files = [];
    for (const block of content) {
      if (!block || block.type !== 'file') continue;
      const attachment = block.attachment;
      if (!attachment) continue;
      const attachmentId = stringValue(attachment.attachmentId);
      if (!attachmentId) continue;
      files.push({
        attachmentId,
        path: stringValue(attachment.path) || stringValue(attachment.name) || '',
        name: stringValue(attachment.name),
        bytes: intValue(attachment.bytes),
        description: stringValue(attachment.description),
      });
    }
    return files;
  }

  function toolResultText(message) {
    const content = message && Array.isArray(message.content) ? message.content : [];
    const blocks = [];
    for (const block of content) {
      if (Array.isArray(block.content)) blocks.push(...block.content);
      else blocks.push(block);
    }
    return blocks
      .filter((block) => block && block.type === 'text')
      .map((block) => (typeof block.text === 'string' ? block.text : ''))
      .join('');
  }

  function isValidToolImage(image) {
    return (
      image &&
      image.attachmentId &&
      ['image/png', 'image/jpeg', 'image/webp', 'image/gif'].includes(image.mediaType) &&
      image.bytes > 0 &&
      image.width > 0 &&
      image.height > 0
    );
  }

  function toolImageReferences(data) {
    if (!data || typeof data !== 'object') return [];
    if (
      data.isError === true ||
      data.message?.isError === true ||
      (data.error != null && data.error !== false)
    ) {
      return [];
    }
    const images = new Map();
    const add = (value) => {
      const image = readImageAttachment(value);
      if (image && isValidToolImage(image) && !images.has(image.attachmentId)) images.set(image.attachmentId, image);
    };
    const visit = (value, depth = 0) => {
      if (!Array.isArray(value) || depth > 16) return;
      for (const block of value) {
        if (!block || typeof block !== 'object') continue;
        if (block.type === 'image') add(block.attachment);
        else if (block.type === 'tool-result' && block.isError !== true) visit(block.content, depth + 1);
      }
    };
    if (Array.isArray(data.images)) data.images.forEach(add);
    visit(data.message?.content ?? data.content);
    const meta = data.meta;
    const candidates = meta?.kind === 'dsh-image-gen-batch' && Array.isArray(meta.images) ? meta.images : meta ? [meta] : [];
    for (const candidate of candidates) {
      if (candidate && candidate.kind === 'dsh-image-gen') add(candidate.attachment);
    }
    return [...images.values()];
  }

  function normalizeRawEvent(sessionId, raw) {
    const data = raw && typeof raw.data === 'object' && raw.data ? raw.data : {};
    const turn = intValue(data.turn);
    const step = intValue(data.step);
    let event;
    switch (raw.type) {
      case 'user/message':
        event = {
          type: 'user/message',
          text: textBlocks(data.content),
          textParts: Array.isArray(data.textParts) ? data.textParts : null,
          requestId: stringValue(data.source?.rpcId),
          source: typeof data.source === 'string' ? data.source : stringValue(data.source?.kind),
          images: imageBlocks(data.content),
          files: fileBlocks(data.content),
          raw: data,
        };
        break;
      case 'assistant/chunk': {
        const chunk = data.chunk && typeof data.chunk === 'object' ? data.chunk : {};
        const chunkType = stringValue(chunk.type);
        event = {
          type: 'assistant/chunk',
          turn,
          step,
          text: stringValue(chunk.text),
          chunkType,
          tool:
            chunkType === 'tool-call-delta'
              ? {
                  id: stringValue(chunk.id),
                  name: stringValue(chunk.name),
                  argumentsDelta: stringValue(chunk.argumentsDelta),
                }
              : null,
          usage: chunk.usage ?? null,
          finish: chunk.reason ? { kind: stringValue(chunk.reason.kind) } : null,
          raw: data,
        };
        break;
      }
      case 'assistant/message': {
        const blocks = Array.isArray(data.message?.content) ? data.message.content : [];
        event = {
          type: 'assistant/message',
          turn,
          step,
          text: blocks
            .filter((block) => block && block.type === 'text')
            .map((block) => (typeof block.text === 'string' ? block.text : ''))
            .join(''),
          reasoning: blocks
            .filter((block) => block && block.type === 'reasoning')
            .map((block) => (typeof block.text === 'string' ? block.text : ''))
            .join(''),
          toolCalls: blocks
            .filter((block) => block && block.type === 'tool-call' && stringValue(block.id) && stringValue(block.name))
            .map((block) => ({ id: block.id, name: block.name, arguments: block.arguments ?? null })),
          images: imageBlocks(blocks),
          usage: data.usage ?? null,
          interrupted: data.interrupted === true,
          stream: data.stream ?? null,
          finish: data.finish ? { kind: stringValue(data.finish.kind), failure: data.finish.failure ?? null } : null,
          raw: data,
        };
        break;
      }
      case 'deliverables/presented':
        event = {
          type: 'deliverables/presented',
          turn,
          callId: stringValue(data.callId),
          files: (Array.isArray(data.files) ? data.files : [])
            .filter((file) => file && stringValue(file.path))
            .map((file) => ({
              path: file.path,
              description: stringValue(file.description),
              name: stringValue(file.name),
              bytes: intValue(file.bytes),
              attachmentId: stringValue(file.attachmentId),
            })),
          raw: data,
        };
        break;
      case 'tool/call':
        event = {
          type: 'tool/call',
          turn,
          step,
          callId: stringValue(data.callId),
          name: stringValue(data.name),
          arguments: data.arguments ?? null,
          raw: data,
        };
        break;
      case 'tool/result':
        event = {
          type: 'tool/result',
          turn,
          step,
          callId:
            stringValue(data.callId) ||
            stringValue(data.message?.toolCallId) ||
            stringValue(data.message?.source?.callId),
          isError:
            (data.error != null && data.error !== false) ||
            data.message?.isError === true ||
            (Array.isArray(data.message?.content) &&
              data.message.content.some((block) => block && block.type === 'tool-result' && block.isError === true)),
          preview: toolResultText(data.message),
          images: toolImageReferences(data),
          output: stringValue(data.output),
          outputTruncated: data.outputTruncated === true,
          error: failureText(data.error),
          raw: data,
        };
        break;
      case 'tool/code-dispatch-start':
      case 'tool/code-dispatch':
      case 'tool/ptc-dispatch':
        event = {
          type: raw.type,
          turn,
          step,
          name: stringValue(data.name),
          arguments: data.arguments ?? null,
          isError: data.isError === true,
          preview: textBlocks(data.content),
          images: toolImageReferences(data),
          output: stringValue(data.output),
          outputTruncated: data.outputTruncated === true,
          error: failureText(data.error),
          rootCallId: stringValue(data.rootCallId),
          parentCallId: stringValue(data.parentCallId),
          subCallId: stringValue(data.subCallId),
          raw: data,
        };
        break;
      case 'turn/start':
      case 'turn/end':
      case 'step/start':
      case 'step/end':
        event = {
          type: raw.type,
          turn,
          step,
          reason: stringValue(data.reason) || stringValue(data.reason?.kind),
          reasonDetails: data.reasonDetails ?? data.reason ?? null,
          raw: data,
        };
        break;
      case 'assistant/attempt':
        event = {
          type: raw.type,
          turn,
          step,
          stream: data.stream ?? null,
          finish: data.finish ? { kind: stringValue(data.finish.kind), failure: data.finish.failure ?? null } : null,
          raw: data,
        };
        break;
      case 'llm/retry':
      case 'llm/retry-started':
        event = {
          type: raw.type,
          turn,
          step,
          retryId: stringValue(data.retryId),
          retry: intValue(data.retry),
          maxRetries: intValue(data.maxRetries),
          delayMs: typeof data.delayMs === 'number' ? data.delayMs : null,
          failure: data.failure ?? null,
          raw: data,
        };
        break;
      case 'session/title':
        event = { type: raw.type, text: stringValue(data.title), raw: data };
        break;
      default:
        event = {
          type: raw.type,
          turn,
          step,
          text: stringValue(data.text),
          name: stringValue(data.name),
          isError: data.error != null && data.error !== false,
          commandId: stringValue(data.commandId),
          args: stringValue(data.args),
          outcome: stringValue(data.outcome),
          sourceEventSeq: intValue(data.sourceEventSeq),
          compactionId: stringValue(data.compactionId),
          sourceCommandId: stringValue(data.sourceCommandId),
          shadowedItemCount: intValue(data.shadowedItemCount),
          shadowedTokenCount: intValue(data.shadowedTokenCount),
          error: failureText(data.error),
          raw: data,
        };
    }
    return {
      sessionId,
      seq: raw.seq,
      time: normalizeEpoch(raw.time),
      event,
    };
  }

  function normalizeLiveEvent(frame) {
    const event = frame.event && typeof frame.event === 'object' ? { ...frame.event } : { type: 'unknown' };
    if (event.raw == null) event.raw = null;
    return {
      sessionId: frame.sessionId,
      seq: frame.seq,
      time: normalizeEpoch(frame.time),
      event,
      surfaceOp: frame.surfaceOp ?? null,
      sourceEventSeqs: frame.sourceEventSeqs ?? null,
    };
  }

  function toolFailed(event) {
    if (event.isError === true) return true;
    const output = event.output != null ? event.output : event.preview || '';
    const exitMatch = /\n\[exit code: (-?\d+)\]$/.exec(output);
    if (exitMatch && Number(exitMatch[1]) !== 0) return true;
    return /\n\[killed by signal: [^\]\n]+\]$/.test(output);
  }

  function toolOutput(event) {
    const output = event.output != null ? event.output : event.preview || '';
    const detail = event.error && event.error.trim() && !output.includes(event.error) ? event.error : null;
    const parts = [];
    if (output) parts.push(output);
    if (detail) parts.push(detail);
    if (event.outputTruncated === true) parts.push('输出已截断，仅显示开头和结尾');
    return parts.join('\n\n');
  }

  function formatArguments(value) {
    if (value == null) return '';
    if (typeof value === 'string') return value;
    try {
      return JSON.stringify(value, null, 2);
    } catch {
      return String(value);
    }
  }

  function streamKeyFor(prefix, event) {
    if (event.turn != null) return `${prefix}${event.turn}-${event.step != null ? event.step : -1}`;
    if (event.step != null) return `${prefix}u-${event.step}`;
    return `${prefix}u`;
  }

  function contextSourceName(event) {
    const plugin = event.raw && event.raw.source && typeof event.raw.source === 'object' ? event.raw.source.plugin : null;
    const fromPlugin = typeof plugin === 'string' && plugin ? plugin : null;
    return fromPlugin || event.source || 'Context';
  }

  class ConversationState {
    constructor(sessionId) {
      this.sessionId = sessionId;
      this.events = new Map();
      this.items = [];
      this.streams = new Map();
      this.statusIndex = new Map();
      this.toolByCallId = new Map();
      this.commandItems = new Map();
      this.filesByTurn = new Map();
      this.presented = new Set();
      this.attemptKeys = new Map();
      this.retryKeys = new Map();
      this.lastSeq = -1;
      this.running = false;
      this.loading = false;
      this.loadingOlder = false;
      this.loaded = false;
      this.hasMore = false;
      this.nextBeforeSeq = null;
      this.historyFormatVersion = null;
      this.error = null;
      this.hasMorePending = false;
      this._itemCounter = 0;
    }

    nextId(prefix) {
      this._itemCounter += 1;
      return `${prefix}-${this._itemCounter}`;
    }

    resetProjection() {
      this.items = [];
      this.streams = new Map();
      this.statusIndex = new Map();
      this.toolByCallId = new Map();
      this.commandItems = new Map();
      this.filesByTurn = new Map();
      this.presented = new Set();
      this.attemptKeys = new Map();
      this.retryKeys = new Map();
      this.lastSeq = -1;
      this.running = false;
    }

    rebuild() {
      const ordered = [...this.events.values()].sort((a, b) => a.seq - b.seq);
      this.resetProjection();
      for (const record of ordered) {
        this.applyEvent(record);
        this.lastSeq = Math.max(this.lastSeq, record.seq);
      }
    }

    ingestLive(record) {
      if (!record || typeof record.seq !== 'number') return false;
      if (this.events.has(record.seq)) return false;
      this.events.set(record.seq, record);
      if (record.seq < this.lastSeq) {
        this.rebuild();
        return true;
      }
      this.applyEvent(record);
      this.lastSeq = Math.max(this.lastSeq, record.seq);
      return true;
    }

    mergeHistory(records) {
      for (const record of records) {
        if (!record || typeof record.seq !== 'number') continue;
        if (!this.events.has(record.seq)) {
          this.events.set(record.seq, record);
        }
      }
      this.rebuild();
      this.loaded = true;
      this.loading = false;
      this.loadingOlder = false;
      this.error = null;
      return true;
    }

    pushItem(item) {
      if (!item.id) item.id = this.nextId(item.kind || 'item');
      if (!Array.isArray(item.images)) item.images = [];
      if (!Array.isArray(item.files)) item.files = [];
      this.items.push(item);
      return item;
    }

    insertItemAfterLastAssistantOfTurn(turn, item) {
      if (turn != null) {
        for (let index = this.items.length - 1; index >= 0; index -= 1) {
          const existing = this.items[index];
          if (existing.kind === 'assistant' && existing.turn === turn) {
            this.items.splice(index + 1, 0, item);
            return item;
          }
        }
      }
      this.items.push(item);
      return item;
    }

    upsertStatus(key, factory) {
      const existing = this.statusIndex.get(key);
      if (existing) {
        const next = factory(existing);
        Object.assign(existing, next);
        return existing;
      }
      const item = factory(null);
      if (!item.id) item.id = this.nextId('status');
      this.statusIndex.set(key, item);
      this.items.push(item);
      return item;
    }

    removeItem(item) {
      const index = this.items.indexOf(item);
      if (index >= 0) this.items.splice(index, 1);
    }

    appendStream(key, kind, title, delta, date, event) {
      let item = this.streams.get(key);
      if (!item) {
        item = {
          id: this.nextId(`stream-${kind}`),
          kind,
          title,
          text: '',
          images: [],
          files: [],
          time: date,
          turn: event.turn ?? null,
          step: event.step ?? null,
          streaming: true,
          _streamKey: key,
        };
        this.streams.set(key, item);
        this.items.push(item);
      }
      if (delta) item.text += delta;
      if (event.turn != null) item.turn = event.turn;
      return item;
    }

    resolveStreamKey(prefix, kind, event) {
      const direct = streamKeyFor(prefix, event);
      if (this.streams.has(direct)) return direct;
      // 历史或旧网关可能缺少 turn/step：回退到最近打开的同类流。
      for (let index = this.items.length - 1; index >= 0; index -= 1) {
        const item = this.items[index];
        if (item.kind !== kind || !item.streaming) continue;
        if (event.turn != null && item.turn != null && item.turn !== event.turn) continue;
        return item._streamKey || direct;
      }
      return direct;
    }

    finalizeOpenNonTurnStreams() {
      for (const item of this.items) {
        if ((item.kind === 'assistant' || item.kind === 'reasoning') && item.streaming) {
          item.streaming = false;
        }
      }
    }

    finalizeTurnStreams(turn, failureTitle) {
      for (const item of this.items) {
        if (item.kind !== 'assistant' && item.kind !== 'reasoning' && item.kind !== 'tool') continue;
        if (turn != null && item.turn != null && item.turn !== turn) continue;
        if (item.kind === 'tool') {
          item.streaming = false;
          if (item.status === 'running' && failureTitle) item.status = 'done';
          continue;
        }
        if (!item.streaming) continue;
        item.streaming = false;
        if (failureTitle) {
          item.title = failureTitle;
          item.isError = failureTitle !== '生成已取消';
        } else {
          item.title = item.kind === 'assistant' ? 'DeepSeek' : '思考过程';
        }
      }
    }

    attachFilesForTurn(turn) {
      if (turn == null) return;
      const files = this.filesByTurn.get(turn);
      if (!files || files.size === 0) return;
      const list = [...files.values()];
      const assistants = this.items.filter((item) => item.kind === 'assistant' && item.turn === turn);
      assistants.forEach((item, index) => {
        item.files = index === assistants.length - 1 ? list : [];
      });
    }

    applyEvent(record) {
      const event = record.event || {};
      const date = normalizeEpoch(record.time);
      const type = event.type;
      const itemId = `${record.sessionId}-${record.seq}`;

      switch (type) {
        case 'user/message': {
          if (event.source == null || event.source === 'user') {
            this.finalizeOpenNonTurnStreams();
            const text = event.text || '';
            const images = Array.isArray(event.images) ? event.images : [];
            const files = Array.isArray(event.files) ? event.files : [];
            if (text || images.length || files.length) {
              const messageId = stringValue(event.raw?.id);
              this.pushItem({
                id: messageId ? `${record.sessionId}-user-${messageId}` : itemId,
                kind: 'user',
                title: '你',
                text,
                images,
                files,
                textParts: event.textParts ?? null,
                requestId: event.requestId ?? null,
                time: date,
                turn: event.turn ?? null,
              });
            }
            this.running = true;
          } else {
            const text = event.text || '';
            const images = Array.isArray(event.images) ? event.images : [];
            const internalTool = event.source === 'tool';
            if (text) {
              this.pushItem({
                id: itemId,
                kind: 'context',
                title: `上下文 · ${contextSourceName(event)}`,
                text,
                images: internalTool ? [] : images,
                time: date,
                turn: event.turn ?? null,
              });
            }
            if (internalTool && images.length && !text) {
              this.pushItem({
                id: `${itemId}-images`,
                kind: 'images',
                title: '',
                text: '',
                images,
                time: date,
                turn: event.turn ?? null,
              });
            }
          }
          break;
        }
        case 'assistant/chunk': {
          const chunkType = event.chunkType;
          if (chunkType === 'text-delta') {
            const key = streamKeyFor('text-', event);
            this.appendStream(key, 'assistant', 'DeepSeek', event.text || '', date, event);
          } else if (chunkType === 'reasoning-delta') {
            const key = streamKeyFor('reason-', event);
            this.appendStream(key, 'reasoning', '思考过程', event.text || '', date, event);
          } else if (chunkType === 'tool-call-delta' && event.tool) {
            const toolId = event.tool.id || streamKeyFor('tool-', event);
            const key = `stream-tool-${toolId}`;
            let item = this.streams.get(key);
            if (!item) {
              item = {
                id: this.nextId('stream-tool'),
                kind: 'tool',
                title: event.tool.name || '正在准备工具调用',
                text: '',
                images: [],
                files: [],
                time: date,
                turn: event.turn ?? null,
                step: event.step ?? null,
                callId: event.tool.id || null,
                status: 'running',
                streaming: true,
                isError: false,
                _streamKey: key,
              };
              this.streams.set(key, item);
              this.items.push(item);
              if (event.tool.id) this.toolByCallId.set(event.tool.id, item);
            }
            if (event.tool.name && (item.title === '正在准备工具调用' || item.title === '工具调用' || !item.callId)) {
              item.title = event.tool.name;
            }
            if (event.tool.argumentsDelta) item.text += event.tool.argumentsDelta;
          }
          break;
        }
        case 'assistant/message': {
          const textKey = this.resolveStreamKey('text-', 'assistant', event);
          const reasonKey = this.resolveStreamKey('reason-', 'reasoning', event);
          const finalText = event.text || '';
          const finalReasoning = event.reasoning || '';
          const images = Array.isArray(event.images) ? event.images : [];
          const interrupted = event.interrupted === true;

          if (finalReasoning) {
            const existingReasoning = this.streams.get(reasonKey);
            if (existingReasoning) {
              existingReasoning.text = finalReasoning;
              existingReasoning.streaming = false;
              existingReasoning.title = '思考过程';
              existingReasoning.isError = interrupted;
            } else {
              const reasoningItem = {
                id: `${itemId}-reason`,
                kind: 'reasoning',
                title: '思考过程',
                text: finalReasoning,
                images: [],
                files: [],
                time: date,
                turn: event.turn ?? null,
                step: event.step ?? null,
                streaming: false,
                isError: interrupted,
                _streamKey: reasonKey,
              };
              this.streams.set(reasonKey, reasoningItem);
              const existingAssistant = this.streams.get(textKey);
              if (existingAssistant) {
                const index = this.items.indexOf(existingAssistant);
                if (index >= 0) this.items.splice(index, 0, reasoningItem);
                else this.items.push(reasoningItem);
              } else {
                this.items.push(reasoningItem);
              }
            }
          }

          const existingAssistant = this.streams.get(textKey);
          if (existingAssistant) {
            if (finalText) existingAssistant.text = finalText;
            if (images.length) existingAssistant.images = images;
            existingAssistant.streaming = false;
            existingAssistant.isError = interrupted;
            existingAssistant.title = interrupted ? '生成已中断' : 'DeepSeek';
            if (event.turn != null) existingAssistant.turn = event.turn;
            if (event.step != null) existingAssistant.step = event.step;
          } else if (finalText || images.length) {
            const assistantItem = {
              id: itemId,
              kind: 'assistant',
              title: interrupted ? '生成已中断' : 'DeepSeek',
              text: finalText,
              images,
              files: [],
              time: date,
              turn: event.turn ?? null,
              step: event.step ?? null,
              streaming: false,
              isError: interrupted,
              _streamKey: textKey,
            };
            this.streams.set(textKey, assistantItem);
            this.items.push(assistantItem);
          }

          for (const call of Array.isArray(event.toolCalls) ? event.toolCalls : []) {
            if (!call || !call.id) continue;
            let tool = this.toolByCallId.get(call.id);
            if (!tool) {
              const streamed = this.streams.get(`stream-tool-${call.id}`);
              if (streamed) {
                tool = streamed;
                this.toolByCallId.set(call.id, tool);
              }
            }
            if (tool) {
              if (call.name) tool.title = call.name;
              if (call.arguments != null) tool.text = formatArguments(call.arguments);
              tool.streaming = false;
            } else {
              tool = {
                id: this.nextId('tool'),
                kind: 'tool',
                title: call.name || '工具调用',
                text: formatArguments(call.arguments),
                images: [],
                files: [],
                time: date,
                turn: event.turn ?? null,
                step: event.step ?? null,
                callId: call.id,
                status: 'running',
                streaming: false,
                isError: false,
              };
              this.toolByCallId.set(call.id, tool);
              this.items.push(tool);
            }
          }
          if (event.turn != null) this.attachFilesForTurn(event.turn);
          break;
        }
        case 'tool/call': {
          const callId = event.callId || null;
          let item = callId ? this.toolByCallId.get(callId) : null;
          if (!item && callId) {
            // 流式 tool-call-delta 有时使用不同临时 id，复用最近的未完成工具卡片。
            for (let index = this.items.length - 1; index >= 0; index -= 1) {
              const candidate = this.items[index];
              if (candidate.kind === 'tool' && candidate.status === 'running' && !candidate.callId) {
                item = candidate;
                item.callId = callId;
                this.toolByCallId.set(callId, item);
                break;
              }
            }
          }
          if (item) {
            if (event.name) item.title = event.name;
            if (event.arguments != null) item.text = formatArguments(event.arguments);
            if (event.turn != null) item.turn = event.turn;
            item.streaming = false;
          } else {
            item = {
              id: itemId,
              kind: 'tool',
              title: event.name || '工具调用',
              text: formatArguments(event.arguments),
              images: [],
              files: [],
              time: date,
              turn: event.turn ?? null,
              step: event.step ?? null,
              callId,
              status: 'running',
              streaming: false,
              isError: false,
            };
            this.items.push(item);
            if (callId) this.toolByCallId.set(callId, item);
          }
          break;
        }
        case 'tool/result': {
          const callId = event.callId || null;
          const output = toolOutput(event);
          const failed = toolFailed(event);
          let item = callId ? this.toolByCallId.get(callId) : null;
          if (!item) {
            for (let index = this.items.length - 1; index >= 0; index -= 1) {
              const candidate = this.items[index];
              if (candidate.kind === 'tool' && candidate.status === 'running') {
                item = candidate;
                break;
              }
            }
          }
          if (item) {
            item.result = output;
            item.status = failed ? 'error' : 'done';
            item.isError = failed;
            item.resultTime = date;
            if (Array.isArray(event.images) && event.images.length) item.images = event.images;
          } else {
            this.pushItem({
              id: itemId,
              kind: 'tool_result',
              title: failed ? '工具执行失败' : '工具结果',
              text: output,
              images: Array.isArray(event.images) ? event.images : [],
              files: [],
              isError: failed,
              time: date,
              turn: event.turn ?? null,
              callId,
            });
          }
          break;
        }
        case 'tool/code-dispatch-start':
        case 'tool/code-dispatch':
        case 'tool/ptc-dispatch': {
          if (Array.isArray(event.images) && event.images.length) {
            this.pushItem({
              id: `${itemId}-images`,
              kind: 'images',
              title: '',
              text: '',
              images: event.images,
              time: date,
              turn: event.turn ?? null,
            });
          }
          break;
        }
        case 'turn/start':
          this.running = true;
          break;
        case 'turn/end': {
          const reason = event.reason || event.reasonDetails?.kind || null;
          const failed = reason === 'error' || reason === 'failed';
          const cancelled = reason === 'aborted' || reason === 'cancelled' || reason === 'canceled';
          const interrupted = reason === 'interrupted';
          let failureLabel = null;
          if (cancelled) failureLabel = '生成已取消';
          else if (failed) failureLabel = '生成失败';
          else if (interrupted) failureLabel = '生成已中断';
          this.finalizeTurnStreams(event.turn, failureLabel);
          if (failureLabel) {
            const details = event.reasonDetails;
            const text = failureText(details?.error ?? details?.failure ?? event.raw?.error) || event.error || '';
            this.pushItem({
              id: itemId,
              kind: 'status',
              title: failureLabel,
              text,
              images: [],
              files: [],
              isError: failed || interrupted,
              time: date,
              turn: event.turn ?? null,
            });
            if (event.turn != null) {
              for (const key of [...this.attemptKeys.keys()]) {
                if (key.startsWith(`${event.turn}-`)) this.attemptKeys.delete(key);
              }
              this.retryKeys.delete(event.turn);
            }
          }
          this.running = false;
          if (event.turn != null) this.attachFilesForTurn(event.turn);
          break;
        }
        case 'assistant/attempt': {
          let finish = event.finish;
          if (!finish && event.stream != null) {
            const stream = event.stream;
            if (Array.isArray(stream)) {
              const last = [...stream].reverse().find((entry) => entry?.chunk?.type === 'finish');
              if (last) finish = last.chunk.reason || null;
            } else if (stream && typeof stream === 'object' && stream.type === 'finish') {
              finish = stream.reason || null;
            }
          }
          const kind = finish?.kind || null;
          const cancelled = ['aborted', 'cancelled', 'canceled'].includes(kind);
          const failure = failureText(finish?.failure || finish?.error);
          if (cancelled || failure) {
            this.pushItem({
              id: itemId,
              kind: 'status',
              title: cancelled ? '生成已取消' : '模型请求失败',
              text: failure || '',
              images: [],
              files: [],
              isError: !cancelled,
              time: date,
              turn: event.turn ?? null,
            });
          }
          break;
        }
        case 'llm/retry':
        case 'llm/retry-started': {
          const key = `retry-${event.retryId || streamKeyFor('r-', event)}`;
          const count =
            event.retry != null
              ? ` (${event.retry}${event.maxRetries != null ? `/${event.maxRetries}` : ''})`
              : '';
          const delay = event.delayMs != null ? ` · ${Math.round(event.delayMs / 100) / 10} 秒` : '';
          const started = type === 'llm/retry-started';
          const failure = failureText(event.failure);
          this.upsertStatus(key, (old) => ({
            id: old?.id || this.nextId('status'),
            kind: 'status',
            title:
              started && old
                ? old.title.replace('正在重试模型请求', '模型请求已重试')
                : `${started ? '模型请求已重试' : '正在重试模型请求'}${count}${delay}`,
            text: failure || old?.text || '',
            images: [],
            files: [],
            isError: false,
            time: date,
            turn: event.turn ?? null,
          }));
          if (event.turn != null) this.retryKeys.set(event.turn, key);
          break;
        }
        case 'deliverables/presented': {
          if (event.turn == null) break;
          if (!this.presented.has(record.seq)) {
            this.presented.add(record.seq);
            const files = this.filesByTurn.get(event.turn) || new Map();
            for (const file of Array.isArray(event.files) ? event.files : []) {
              if (file && file.path) files.set(file.path, file);
            }
            this.filesByTurn.set(event.turn, files);
            this.attachFilesForTurn(event.turn);
          }
          break;
        }
        case 'command/run': {
          const commandId = event.commandId || event.raw?.commandId;
          if (!commandId) break;
          const item = {
            id: `${record.sessionId}-command-${commandId}`,
            kind: 'status',
            title: event.name || event.raw?.name || 'command',
            text: '运行中…',
            images: [],
            files: [],
            isError: false,
            time: date,
            commandId,
          };
          this.commandItems.set(commandId, item);
          this.statusIndex.set(`command-${commandId}`, item);
          this.items.push(item);
          break;
        }
        case 'compaction/start': {
          const commandId = event.sourceCommandId || event.raw?.sourceCommandId || event.compactionId || event.raw?.compactionId;
          if (!commandId) break;
          const key = `command-${commandId}`;
          this.upsertStatus(key, (old) => ({
            id: old?.id || `${record.sessionId}-command-${commandId}`,
            kind: 'status',
            title: old?.title || 'compact',
            text: '正在压缩上下文…',
            images: [],
            files: [],
            isError: false,
            time: date,
            commandId,
          }));
          break;
        }
        case 'compaction/summary': {
          const commandId = event.sourceCommandId || event.raw?.sourceCommandId || event.compactionId || event.raw?.compactionId;
          if (!commandId) break;
          const items = event.shadowedItemCount ?? event.raw?.shadowedItemCount;
          const tokens = event.shadowedTokenCount ?? event.raw?.shadowedTokenCount;
          const key = `command-${commandId}`;
          this.upsertStatus(key, (old) => ({
            id: old?.id || `${record.sessionId}-command-${commandId}`,
            kind: 'status',
            title: old?.title || 'compact',
            text:
              items != null && tokens != null
                ? `已压缩 ${items} 条上下文记录（约 ${tokens} tokens）`
                : event.text || old?.text || '压缩完成',
            images: [],
            files: [],
            isError: false,
            time: date,
            commandId,
          }));
          break;
        }
        case 'compaction/end': {
          const commandId = event.sourceCommandId || event.raw?.sourceCommandId || event.compactionId || event.raw?.compactionId;
          if (!commandId) break;
          const key = `command-${commandId}`;
          if (this.statusIndex.has(key)) {
            this.upsertStatus(key, (old) => {
              const failed = event.isError === true || ['error', 'failed', 'failure'].includes(event.outcome);
              if (failed) {
                return { ...old, text: event.text || '压缩失败', isError: true, time: date };
              }
              return old.text === '正在压缩上下文…' ? { ...old, text: '压缩完成', time: date } : old;
            });
          }
          break;
        }
        case 'command/done': {
          const commandId = event.commandId || event.raw?.commandId;
          if (!commandId) break;
          const outcome = event.outcome || event.raw?.outcome;
          const failed =
            event.isError === true || outcome === 'error' || outcome === 'failed' || outcome === 'failure';
          const key = `command-${commandId}`;
          this.upsertStatus(key, (old) => ({
            id: old?.id || `${record.sessionId}-command-${commandId}`,
            kind: 'status',
            title: old?.title || 'command',
            text:
              old && old.title === 'compact' && old.text !== '运行中…' && old.text !== '正在压缩上下文…' && !failed
                ? old.text
                : event.text || (failed ? '执行失败' : '已完成'),
            images: [],
            files: [],
            isError: failed,
            time: date,
            commandId,
          }));
          break;
        }
        default:
          break;
      }
    }
  }

  global.DshProtocol = {
    ConversationState,
    normalizeRawEvent,
    normalizeLiveEvent,
    normalizeEpoch,
    failureText,
    toolFailed,
    toolOutput,
    formatArguments,
    readImageAttachment,
  };
})(typeof window !== 'undefined' ? window : globalThis);
