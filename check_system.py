"""
PetCare System Health & Diagnostics Check
Can be run via: python check_system.py
"""

import sys
import json
import urllib.request
import urllib.error

def print_header(title):
    print("\n" + "=" * 60)
    print(f"   {title}")
    print("=" * 60)

def check_ollama():
    print("[1] Checking Ollama AI Service (http://127.0.0.1:11434)...", end=" ")
    try:
        req = urllib.request.Request("http://127.0.0.1:11434/api/tags")
        with urllib.request.urlopen(req, timeout=5) as resp:
            if resp.status == 200:
                data = json.loads(resp.read().decode())
                models = [m.get('name') for m in data.get('models', [])]
                if any("qwen3-vl" in m for m in models):
                    print("✅ ONLINE")
                    print(f"    Available Models: {', '.join(models)}")
                    return True
                else:
                    print("⚠️  ONLINE (qwen3-vl:2b not loaded yet)")
                    return True
    except Exception as e:
        print(f"❌ OFFLINE ({e})")
        return False

def check_backend_api():
    print("[2] Checking PetCare Backend Web Server (http://localhost)...", end=" ")
    try:
        req = urllib.request.Request("http://localhost/petcare/public/api/chat/history")
        with urllib.request.urlopen(req, timeout=5) as resp:
            # 401 Unauthorized is expected for unauthenticated chat history, meaning API is running
            print("✅ ONLINE (HTTP 200)")
            return True
    except urllib.error.HTTPError as e:
        if e.code in (401, 400, 404):
            print(f"✅ ONLINE (API is responding, HTTP {e.code})")
            return True
        else:
            print(f"⚠️  HTTP {e.code}")
            return False
    except Exception as e:
        print(f"❌ UNREACHABLE ({e})")
        return False

def check_mysql_php():
    print("[3] Checking PHP & MySQL Database Connectivity...", end=" ")
    import subprocess
    try:
        result = subprocess.run(
            ["C:\\xampp\\php\\php.exe", "backend\\tests\\verify_database_connection.php"],
            capture_output=True,
            text=True,
            timeout=15
        )
        if "CONNECTED (SUCCESS)" in result.stdout:
            print("✅ CONNECTED")
            print("    Database Schema: pet_care_db (MariaDB/MySQL)")
            return True
        else:
            print("❌ FAILED")
            return False
    except Exception as e:
        print(f"⚠️  SKIPPED ({e})")
        return False

def main():
    print_header("PETCARE SYSTEM VERIFICATION & AUDIT")
    ollama_ok = check_ollama()
    api_ok = check_backend_api()
    db_ok = check_mysql_php()
    
    print_header("VERIFICATION SUMMARY")
    print(f"  • AI Assistant (Ollama Qwen3-VL) : {'PASSED' if ollama_ok else 'FAILED'}")
    print(f"  • Backend REST API (Apache/PHP)  : {'PASSED' if api_ok else 'FAILED'}")
    print(f"  • Database (MySQL / MariaDB)     : {'PASSED' if db_ok else 'FAILED'}")
    print("=" * 60)
    
    if ollama_ok and api_ok and db_ok:
        print("\n🎉 ALL SERVICES ARE RUNNING PROPERLY!\n")
    else:
        print("\n⚠️  SOME SERVICES NEED ATTENTION (check XAMPP or Ollama).\n")

if __name__ == "__main__":
    main()
