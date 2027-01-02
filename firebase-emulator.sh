#!/bin/bash
# Firebase Emulator Startup Script
# Usage: ./firebase-emulator.sh

set -e

echo "🚀 Starting Firebase Emulator Suite..."
echo ""
echo "📍 Emulator Services:"
echo "  🔐 Authentication: http://localhost:9099"
echo "  💾 Realtime Database: http://localhost:9000"
echo "  📦 Storage: http://localhost:9199"
echo "  🌐 Emulator UI: http://localhost:4000"
echo "  ⚙️  Functions: http://localhost:5001"
echo ""
echo "⏳ Starting services..."
echo ""

firebase emulators:start --import=./firebase-emulator-data --export-on-exit

echo ""
echo "✅ Emulator Suite stopped"
