const http = require('node:http')
const { BlockList } = require('node:net')

const [address, network, prefix] = process.argv.slice(2)
const clients = new BlockList()
clients.addSubnet(network, Number(prefix), 'ipv4')

const server = http.createServer((request, response) => {
  if (!clients.check(request.socket.remoteAddress, 'ipv4')) {
    response.writeHead(403).end()
    return
  }
  const upstream = http.request({
    hostname: '127.0.0.1',
    port: 38081,
    method: request.method,
    path: request.url,
    headers: { ...request.headers, host: '127.0.0.1:38081' }
  }, result => {
    response.writeHead(result.statusCode, result.headers)
    result.pipe(response)
  })
  upstream.on('error', () => {
    if (!response.headersSent) response.writeHead(502)
    response.end()
  })
  response.on('close', () => upstream.destroy())
  request.pipe(upstream)
})

server.listen(38182, address, () => console.log('Mobile: http://' + address + ':38182/'))
