import json
import time
from http.server import BaseHTTPRequestHandler, HTTPServer

PORT = 5000
SECRET_KEY = "my-super-secret-key"

class MockAnalysisHandler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path == '/analyze':
            # 1. 보안 검사 (Secret Key)
            auth_header = self.headers.get('X-Internal-Secret')
            if auth_header != SECRET_KEY:
                self.send_response(401)
                self.end_headers()
                self.wfile.write(b'{"error": "Unauthorized"}')
                print("[-] Unauthorized request blocked.")
                return

            # 2. 바디 데이터 읽기 (디버깅용 출력)
            content_length = int(self.headers.get('Content-Length', 0))
            if content_length > 0:
                post_data = self.rfile.read(content_length)
                print(f"[+] Received Data: {post_data.decode('utf-8')}")

            # 3. AI 연산을 흉내내는 딜레이 (2초)
            print("[*] Analyzing data... (simulated 2s delay)")
            time.sleep(2)

            # 4. 가짜 분석 결과 반환
            response_data = {
                "fatigueScore": 80,
                "sleepStatus": "POOR",
                "activityStatus": "GOOD",
                "heartRateStatus": "NORMAL",
                "bodyStatus": "FAIR",
                "fatigueLevel": "HIGH",
                "mainFactors": "수면 부족, 강도 높은 활동",
                "analysisSummary": "오늘 수면 시간이 부족한 반면 활동 칼로리 소모가 많아 전반적인 피로도가 80점으로 높게 측정되었습니다.",
                "recommendationSummary": "오늘은 무리한 운동을 피하고 일찍 취침하여 피로를 회복하는 것을 권장합니다."
            }

            self.send_response(200)
            self.send_header('Content-type', 'application/json; charset=utf-8')
            self.end_headers()
            self.wfile.write(json.dumps(response_data, ensure_ascii=False).encode('utf-8'))
            print("[+] Response sent.")

        else:
            self.send_response(404)
            self.end_headers()

def run(server_class=HTTPServer, handler_class=MockAnalysisHandler):
    server_address = ('', PORT)
    httpd = server_class(server_address, handler_class)
    print(f"Starting Mock Analysis Server on port {PORT}...")
    httpd.serve_forever()

if __name__ == '__main__':
    run()
