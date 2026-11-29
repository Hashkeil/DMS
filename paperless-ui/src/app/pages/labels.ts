import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService, errorMessage } from '../core/api.service';
import { LabelRequest, LabelResponse } from '../core/models';
import { fieldError, notBlank } from '../core/validation';

const LABEL_MAX_LENGTH = 50;
const DEFAULT_COLOR = '#4F46E5';

@Component({
  selector: 'app-labels',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="page-head">
      <div>
        <h1>Labels</h1>
        <p class="subtle">Tag documents with short, colourful labels.</p>
      </div>
      <a routerLink="/" class="back-link">← Back to documents</a>
    </div>

    @if (error()) {
      <div class="alert error" role="alert">{{ error() }}</div>
    }
    @if (notice()) {
      <div class="alert success" role="status">{{ notice() }}</div>
    }

    <div class="settings-grid">
      <section class="card">
        <h2>{{ editing() ? 'Edit label' : 'New label' }}</h2>
        <form [formGroup]="form" (ngSubmit)="save()">
          <label>
            Name *
            <input formControlName="name" placeholder="e.g. Contract" maxlength="50" />
          </label>
          @if (fieldError(form.controls.name); as msg) {
            <span class="field-error">{{ msg }}</span>
          }

          <label>
            Color
            <span class="color-row">
              <input type="color" formControlName="color" aria-label="Label color" />
              <span class="color-value">{{ form.controls.color.value }}</span>
            </span>
          </label>

          <div class="actions">
            <button type="submit" class="button primary" [disabled]="form.invalid || saving()">
              @if (saving()) {
                <span class="btn-spinner" aria-hidden="true"></span>
              }
              {{ editing() ? 'Save changes' : 'Create label' }}
            </button>
            @if (editing()) {
              <button type="button" class="button secondary" (click)="cancelEdit()" [disabled]="saving()">
                Cancel
              </button>
            }
          </div>
        </form>
      </section>

      <section class="card table-card" aria-label="Labels table" tabindex="0">
        @if (loading()) {
          <div class="empty-state">
            <div class="spinner" aria-hidden="true"></div>
            <p>Loading labels…</p>
          </div>
        } @else if (labels().length === 0) {
          <div class="empty-state">
            <h3>No labels yet</h3>
            <p class="subtle">Create your first label with the form.</p>
          </div>
        } @else {
          <table>
            <thead>
              <tr>
                <th>Label</th>
                <th>Color</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (label of labels(); track label.id) {
                <tr [class.row-editing]="editing()?.id === label.id">
                  <td>
                    <span class="chip tag">
                      <span class="chip-dot" [style.background]="label.color ?? DEFAULT_COLOR"></span>
                      {{ label.name }}
                    </span>
                  </td>
                  <td class="cell-muted">{{ label.color ?? '–' }}</td>
                  <td class="row-actions">
                    <button
                      type="button"
                      class="button secondary small"
                      (click)="startEdit(label)"
                      [disabled]="deleting() === label.id"
                    >
                      Edit
                    </button>
                    <button
                      type="button"
                      class="button danger-outline small"
                      (click)="remove(label)"
                      [disabled]="deleting() === label.id"
                    >
                      Delete
                    </button>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
      </section>
    </div>
  `,
})
export class Labels implements OnInit {
  private readonly api = inject(ApiService);
  private readonly builder = inject(NonNullableFormBuilder);

  protected readonly fieldError = fieldError;
  protected readonly DEFAULT_COLOR = DEFAULT_COLOR;
  protected readonly labels = signal<LabelResponse[]>([]);
  protected readonly editing = signal<LabelResponse | null>(null);
  protected readonly loading = signal(true);
  protected readonly saving = signal(false);
  protected readonly deleting = signal<number | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);

  protected readonly form = this.builder.group({
    name: ['', [Validators.required, notBlank, Validators.maxLength(LABEL_MAX_LENGTH)]],
    color: [DEFAULT_COLOR, [Validators.pattern(/^#[0-9A-Fa-f]{6}$/)]],
  });

  ngOnInit(): void {
    this.load();
  }

  protected startEdit(label: LabelResponse): void {
    this.editing.set(label);
    this.form.setValue({ name: label.name, color: label.color ?? DEFAULT_COLOR });
    this.error.set(null);
    this.notice.set(null);
  }

  protected cancelEdit(): void {
    this.editing.set(null);
    this.form.reset({ name: '', color: DEFAULT_COLOR });
    this.error.set(null);
    this.notice.set(null);
  }

  protected save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    const request: LabelRequest = { name: value.name.trim(), color: value.color };
    const editing = this.editing();
    this.saving.set(true);
    this.error.set(null);
    this.notice.set(null);
    const call = editing
      ? this.api.updateLabel(editing.id, request)
      : this.api.createLabel(request);
    call.subscribe({
      next: (label) => {
        this.labels.update((list) =>
          (editing
            ? list.map((item) => (item.id === label.id ? label : item))
            : [...list, label]
          ).sort((a, b) => a.name.localeCompare(b.name)),
        );
        this.notice.set(`Label "${label.name}" ${editing ? 'updated' : 'created'}.`);
        this.editing.set(null);
        this.form.reset({ name: '', color: DEFAULT_COLOR });
        this.saving.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(errorMessage(err));
        this.saving.set(false);
      },
    });
  }

  protected remove(label: LabelResponse): void {
    if (!confirm(`Delete label "${label.name}"? It will be removed from all documents.`)) {
      return;
    }
    if (this.editing()?.id === label.id) {
      this.cancelEdit();
    }
    this.deleting.set(label.id);
    this.error.set(null);
    this.notice.set(null);
    this.api.deleteLabel(label.id).subscribe({
      next: () => {
        this.labels.update((list) => list.filter((item) => item.id !== label.id));
        this.notice.set(`Label "${label.name}" deleted.`);
        this.deleting.set(null);
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(errorMessage(err));
        this.deleting.set(null);
      },
    });
  }

  private load(): void {
    this.api.getLabels().subscribe({
      next: (labels) => {
        this.labels.set([...labels].sort((a, b) => a.name.localeCompare(b.name)));
        this.loading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(errorMessage(err));
        this.loading.set(false);
      },
    });
  }
}
