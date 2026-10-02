const http = require('http');

const data = JSON.stringify({
  fullName: 'Test User',
  email: 'test@example.com',
  password: 'password',
  role: 'USER'
});

const req = http.request({
  hostname: 'localhost',
  port: 8080,
  path: '/auth/register/local',
  method: 'POST',
  headers: {
    'Content-Type': 'application/json',
    'Content-Length': data.length
  }
}, (res) => {
  let body = '';
  res.on('data', d => body += d);
  res.on('end', () => {
    console.log('Register response:', body);
    const token = JSON.parse(body).data.token;
    
    // Now call GET /vehicles with token
    http.get({
      hostname: 'localhost',
      port: 8080,
      path: '/vehicles',
      headers: {
        'Authorization': `Bearer ${token}`
      }
    }, (res2) => {
      let body2 = '';
      res2.on('data', d => body2 += d);
      res2.on('end', () => {
        console.log('GET /vehicles response:', res2.statusCode, body2.substring(0, 100) + '...');
      });
    });
  });
});

req.write(data);
req.end();
