const http = require('node:http');

const messages = [];

http.createServer((request, response) => {
  if (request.method === 'GET' && request.url === '/health') {
    response.writeHead(200);
    response.end('ok');
    return;
  }
  if (request.method === 'GET' && request.url === '/messages') {
    response.writeHead(200, { 'content-type': 'application/json' });
    response.end(JSON.stringify(messages));
    return;
  }
  if (request.url === '/botlocal-test-token/getMe') {
    response.writeHead(200, { 'content-type': 'application/json' });
    response.end(JSON.stringify({ ok: true, result: { id: 382, is_bot: true, first_name: 'Smoke' } }));
    return;
  }
  if (request.method !== 'POST' || request.url !== '/botlocal-test-token/sendMessage') {
    response.writeHead(404);
    response.end();
    return;
  }
  let body = '';
  request.on('data', chunk => { body += chunk; });
  request.on('end', () => {
    try {
      const message = JSON.parse(body);
      if (message.chat_id !== 'local-smoke-chat' || typeof message.text !== 'string') {
        throw new Error('Unexpected chat or message');
      }
      messages.push(message);
      response.writeHead(200, { 'content-type': 'application/json' });
      response.end(JSON.stringify({ ok: true, result: { message_id: messages.length, text: message.text } }));
    } catch {
      response.writeHead(400, { 'content-type': 'application/json' });
      response.end(JSON.stringify({ ok: false }));
    }
  });
}).listen(8080, '0.0.0.0');
