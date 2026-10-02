import math
import urllib.request
import json

A = {"lat": 21.0285, "lng": 105.8048}
B = {"lat": 21.0285, "lng": 105.8542}

# Direct
url1 = f"https://router.project-osrm.org/route/v1/driving/{A['lng']},{A['lat']};{B['lng']},{B['lat']}?overview=full&geometries=geojson"

# Vectors
dx = B['lng'] - A['lng']
dy = B['lat'] - A['lat']
mx = A['lng'] + dx/2
my = A['lat'] + dy/2

# Perpendicular offsets
offset = 0.2 # 20% of distance
px1 = -dy * offset
py1 = dx * offset
px2 = dy * offset
py2 = -dx * offset

m1 = {"lng": mx + px1, "lat": my + py1}
m2 = {"lng": mx + px2, "lat": my + py2}

url2 = f"https://router.project-osrm.org/route/v1/driving/{A['lng']},{A['lat']};{m1['lng']},{m1['lat']};{B['lng']},{B['lat']}?overview=full&geometries=geojson"
url3 = f"https://router.project-osrm.org/route/v1/driving/{A['lng']},{A['lat']};{m2['lng']},{m2['lat']};{B['lng']},{B['lat']}?overview=full&geometries=geojson"

def get_dist(url):
    req = urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0'})
    with urllib.request.urlopen(req) as response:
        data = json.loads(response.read().decode())
        if data['code'] == 'Ok':
            return data['routes'][0]['distance'], data['routes'][0]['duration']
    return None

print("Direct:", get_dist(url1))
print("Alt 1:", get_dist(url2))
print("Alt 2:", get_dist(url3))
