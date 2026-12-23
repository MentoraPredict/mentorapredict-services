// A mail server that delivers nothing: it keeps what it receives and shows it over HTTP.
const http = require('node:http');
const net = require('node:net');

const messages = [];

net.createServer((socket) => {
  let buffer = '';
  let data = null;
  let login = 0;
  let message = { to: [] };
  const reply = (line) => socket.write(`${line}\r\n`);
  reply('220 mock ESMTP');

  socket.on('error', () => {});
  socket.on('data', (chunk) => {
    buffer += chunk.toString('utf8');
    let end;
    while ((end = buffer.indexOf('\r\n')) >= 0) {
      const line = buffer.slice(0, end);
      buffer = buffer.slice(end + 2);
      if (data) {
        if (line === '.') {
          messages.push({ ...message, raw: data.join('\r\n') });
          data = null;
          message = { to: [] };
          reply('250 queued');
        } else {
          data.push(line.startsWith('.') ? line.slice(1) : line);
        }
      } else if (login > 0) {
        reply(login === 1 ? '334 UGFzc3dvcmQ6' : '235 ok');
        login = login === 1 ? 2 : 0;
      } else if (/^EHLO|^HELO/i.test(line)) {
        reply('250-mock');
        reply('250 AUTH PLAIN LOGIN');
      } else if (/^AUTH LOGIN$/i.test(line)) {
        login = 1;
        reply('334 VXNlcm5hbWU6');
      } else if (/^AUTH/i.test(line)) {
        reply('235 ok');
      } else if (/^MAIL FROM:/i.test(line)) {
        message.from = line.slice(10).trim();
        reply('250 ok');
      } else if (/^RCPT TO:/i.test(line)) {
        message.to.push(line.slice(8).trim());
        reply('250 ok');
      } else if (/^DATA$/i.test(line)) {
        data = [];
        reply('354 end with a dot');
      } else if (/^QUIT/i.test(line)) {
        reply('221 bye');
        socket.end();
      } else {
        reply('250 ok');
      }
    }
  });
}).listen(1025, '0.0.0.0');

// The HTML of a message with its inline images, to see it in the browser.
function view(raw) {
  let html = 'No message yet';
  const images = {};
  for (const part of raw.split(/\r\n--[^\r\n]+/)) {
    const end = part.indexOf('\r\n\r\n');
    const head = part.slice(0, end);
    const body = part.slice(end + 4);
    let content = Buffer.from(body);
    if (/Transfer-Encoding: base64/i.test(head)) content = Buffer.from(body, 'base64');
    if (/quoted-printable/i.test(head)) {
      const text = body.replace(/=\r\n/g, '')
        .replace(/=([0-9A-F]{2})/g, (_, hex) => String.fromCharCode(Number.parseInt(hex, 16)));
      content = Buffer.from(text, 'latin1');
    }
    if (/Content-Type: text\/html/i.test(head)) html = content.toString('utf8');
    const id = /Content-ID: <([^>]+)>/i.exec(head);
    if (id) images[id[1]] = content.toString('base64');
  }
  return Object.entries(images)
    .reduce((page, [id, data]) => page.replaceAll(`cid:${id}`, `data:image/png;base64,${data}`), html);
}

http.createServer((request, response) => {
  if (request.url === '/last') {
    response.writeHead(200, { 'content-type': 'text/html; charset=utf-8' });
    response.end(view(messages.at(-1)?.raw ?? ''));
    return;
  }
  response.writeHead(200, { 'content-type': 'application/json' });
  response.end(request.url === '/messages' ? JSON.stringify(messages) : '"ok"');
}).listen(8025, '0.0.0.0');
