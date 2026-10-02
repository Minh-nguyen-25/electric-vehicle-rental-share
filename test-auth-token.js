const http = require('http');

const data = JSON.stringify({
  username: 'minhnguyennd2005@gmail.com',
  password: '123'
});

const req = http.request({
  hostname: 'localhost',
  port: 8080,
  path: '/auth/login',
  method: 'POST',
  headers: {
    'Content-Type': 'application/json',
    'Content-Length': data.length
  }
}, (res) => {
  let body = '';
  res.on('data', d => body += d);
  res.on('end', () => {
    try {
      const parsed = JSON.parse(body);
      if (parsed.data && parsed.data.token) {
        const token = parsed.data.token;
        console.log("Got token.");
        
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
            console.log("GET /vehicles response with token:", res2.statusCode);
            console.log("Data length:", body2.length);
            console.log(body2.substring(0, 200));
          });
        });
      } else {
        console.log("Login failed:", body);
      }
    } catch(e) {
      console.log("Error:", e.message);
    }
  });
});

req.write(data);
req.end();
