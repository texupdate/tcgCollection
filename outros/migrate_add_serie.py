#!/usr/bin/env python3
"""
Script para adicionar coluna 'serie' na tabela collections.
"""

from app import app, db, Collection

def add_serie_column():
    with app.app_context():
        print("🔧 Adicionando coluna 'serie' na tabela collections...")
        
        try:
            # Tentar adicionar a coluna (SQLite)
            with db.engine.connect() as conn:
                # Verificar se a coluna já existe
                result = conn.execute(db.text("PRAGMA table_info(collections)"))
                columns = [row[1] for row in result]
                
                if 'serie' in columns:
                    print("✅ Coluna 'serie' já existe!")
                    return
                
                # Adicionar coluna
                conn.execute(db.text("ALTER TABLE collections ADD COLUMN serie INTEGER DEFAULT 1"))
                conn.commit()
                print("✅ Coluna 'serie' adicionada com sucesso!")
                
                # Atualizar todas as coleções existentes com serie = 1
                collections = Collection.query.all()
                for col in collections:
                    if not hasattr(col, 'serie') or col.serie is None:
                        col.serie = 1
                db.session.commit()
                print(f"✅ {len(collections)} coleções atualizadas com serie = 1")
                
        except Exception as e:
            print(f"❌ Erro: {e}")
            db.session.rollback()

if __name__ == '__main__':
    add_serie_column()
