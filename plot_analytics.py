#!/usr/bin/env python3
"""
Построение графиков из summary.csv (аналитика симуляции).
Использование:
    python plot_analytics.py analytics/summary.csv
"""
import sys
import os
import glob
import pandas as pd
import matplotlib.pyplot as plt
import numpy as np

if len(sys.argv) < 2:
    print("Usage: python plot_analytics.py <path-to-summary.csv>")
    sys.exit(1)

csv_path = sys.argv[1]
if not os.path.exists(csv_path):
    print(f"File not found: {csv_path}")
    sys.exit(1)

df = pd.read_csv(csv_path)
out_dir = os.path.dirname(csv_path) or "."
os.makedirs(out_dir, exist_ok=True)

# --- 1. Популяция и семена ---
plt.figure(figsize=(12, 4))
plt.plot(df["tick"], df["population"], label="Trees", linewidth=2)
plt.plot(df["tick"], df["seeds"], label="Seeds", linewidth=2)
plt.xlabel("Tick")
plt.ylabel("Count")
plt.title("Population dynamics")
plt.legend()
plt.grid(True, alpha=0.3)
plt.tight_layout()
plt.savefig(os.path.join(out_dir, "population.png"), dpi=150)
plt.close()

# --- Автоматический сбор полей из summary.csv ---
# Ищем все колонки, которые заканчиваются на _avg
# field = column без "_avg"
fields = []
for col in df.columns:
    if col.endswith("_avg"):
        field_name = col[:-4]  # убираем "_avg"
        # Проверяем, что есть парные _std, _min, _max
        if (field_name + "_std" in df.columns and
            field_name + "_min" in df.columns and
            field_name + "_max" in df.columns):
            fields.append(field_name)

if not fields:
    print("Warning: no fields with _avg/_std/_min/_max found in summary.csv")
    sys.exit(0)

print(f"Найдено полей для графиков: {len(fields)}")
for f in fields:
    print(f"  {f}")

# --- 2. Тренд всех параметров (avg ± std) ---
n_fields = len(fields)
n_cols = 3
n_rows = (n_fields + n_cols - 1) // n_cols  # ceil

fig, axes = plt.subplots(n_rows, n_cols, figsize=(18, 3 * n_rows + 4))
axes = axes.flatten() if n_fields > 1 else [axes]

for i, f in enumerate(fields):
    ax = axes[i]
    ax.plot(df["tick"], df[f + "_avg"], label="avg", linewidth=2)
    ax.fill_between(df["tick"],
                    df[f + "_avg"] - df[f + "_std"],
                    df[f + "_avg"] + df[f + "_std"],
                    alpha=0.2, label="±1σ")
    ax.set_title(f, fontsize=10)
    ax.set_xlabel("Tick", fontsize=8)
    ax.grid(True, alpha=0.3)
    ax.legend(fontsize=7)

# Скрыть пустые ячейки
for j in range(n_fields, len(axes)):
    axes[j].set_visible(False)

plt.tight_layout()
plt.savefig(os.path.join(out_dir, "parameters.png"), dpi=150)
plt.close()

print(f"\nСохранено в {out_dir}:")
print(f"  population.png")
print(f"  parameters.png")
print(f"\nСнапшотов: {len(df)}")
print(f"Начальная популяция: {df['population'].iloc[0]}")
print(f"Конечная популяция: {df['population'].iloc[-1]}")
print(f"Максимум популяции: {df['population'].max()} (тик {df.loc[df['population'].idxmax(), 'tick']})")

# --- 3. Гистограммы (последний full_*.csv) ---
full_files = sorted(glob.glob(os.path.join(out_dir, "full_*.csv")),
                    key=lambda x: int(x.split('_')[-1].split('.')[0]))
if full_files:
    full = pd.read_csv(full_files[-1])

    # Поля в full_*.csv — те же, что в summary (без _avg/_std/_min/_max)
    # Но в full_*.csv они просто называются field_name (без суффикса)
    full_fields = [f for f in fields if f in full.columns]

    if full_fields:
        n_full = len(full_fields)
        n_rows_full = (n_full + n_cols - 1) // n_cols
        fig, axes = plt.subplots(n_rows_full, n_cols, figsize=(18, 3 * n_rows_full + 4))
        axes = axes.flatten() if n_full > 1 else [axes]

        for i, f in enumerate(full_fields):
            axes[i].hist(full[f], bins=20, edgecolor='black', alpha=0.7)
            axes[i].set_title(f"{f} (n={len(full)})", fontsize=10)
            axes[i].grid(True, alpha=0.3)

        for j in range(n_full, len(axes)):
            axes[j].set_visible(False)

        plt.tight_layout()
        plt.savefig(os.path.join(out_dir, "distribution_last.png"), dpi=150)
        plt.close()
        print("  distribution_last.png")

    # --- 4. Топ-10 деревьев по узлам ---
    # Собираем колонки: базовые + все числовые поля из full_*.csv
    base_cols = ["uuid", "age", "nodes", "leaves", "energy", "water", "minerals"]
    # Добавляем все поля генома (которые есть в full_*.csv)
    extra_cols = [f for f in fields if f in full.columns]
    all_cols = [c for c in base_cols if c in full.columns] + extra_cols

    top = full.nlargest(10, "nodes")[all_cols]
    top.to_csv(os.path.join(out_dir, "top10_trees.csv"), index=False)
    print("  top10_trees.csv")
