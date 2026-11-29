import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService, errorMessage } from '../core/api.service';
import { CategoryRequest, CategoryResponse } from '../core/models';
import { MAX_LENGTH, fieldError, notBlank } from '../core/validation';

@Component({
  selector: 'app-categories',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="page-head">
      <div>
        <h1>Categories</h1>
        <p class="subtle">Group documents so they are easier to find and filter.</p>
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
        <h2>{{ editing() ? 'Edit category' : 'New category' }}</h2>
        <form [formGroup]="form" (ngSubmit)="save()">
          <label>
            Name *
            <input formControlName="name" placeholder="e.g. Invoices" />
          </label>
          @if (fieldError(form.controls.name); as msg) {
            <span class="field-error">{{ msg }}</span>
          }

          <label>
            Description
            <textarea formControlName="description" rows="3" placeholder="Optional notes…"></textarea>
          </label>

          <div class="actions">
            <button type="submit" class="button primary" [disabled]="form.invalid || saving()">
              @if (saving()) {
                <span class="btn-spinner" aria-hidden="true"></span>
              }
              {{ editing() ? 'Save changes' : 'Create category' }}
            </button>
            @if (editing()) {
              <button type="button" class="button secondary" (click)="cancelEdit()" [disabled]="saving()">
                Cancel
              </button>
            }
          </div>
        </form>
      </section>

      <section class="card table-card" aria-label="Categories table" tabindex="0">
        @if (loading()) {
          <div class="empty-state">
            <div class="spinner" aria-hidden="true"></div>
            <p>Loading categories…</p>
          </div>
        } @else if (categories().length === 0) {
          <div class="empty-state">
            <h3>No categories yet</h3>
            <p class="subtle">Create your first category with the form.</p>
          </div>
        } @else {
          <table>
            <thead>
              <tr>
                <th>Name</th>
                <th>Description</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (category of categories(); track category.id) {
                <tr [class.row-editing]="editing()?.id === category.id">
                  <td><span class="chip category">{{ category.name }}</span></td>
                  <td class="cell-muted">{{ category.description || '–' }}</td>
                  <td class="row-actions">
                    <button
                      type="button"
                      class="button secondary small"
                      (click)="startEdit(category)"
                      [disabled]="deleting() === category.id"
                    >
                      Edit
                    </button>
                    <button
                      type="button"
                      class="button danger-outline small"
                      (click)="remove(category)"
                      [disabled]="deleting() === category.id"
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
export class Categories implements OnInit {
  private readonly api = inject(ApiService);
  private readonly builder = inject(NonNullableFormBuilder);

  protected readonly fieldError = fieldError;
  protected readonly categories = signal<CategoryResponse[]>([]);
  protected readonly editing = signal<CategoryResponse | null>(null);
  protected readonly loading = signal(true);
  protected readonly saving = signal(false);
  protected readonly deleting = signal<number | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);

  protected readonly form = this.builder.group({
    name: ['', [Validators.required, notBlank, Validators.maxLength(MAX_LENGTH)]],
    description: [''],
  });

  ngOnInit(): void {
    this.load();
  }

  protected startEdit(category: CategoryResponse): void {
    this.editing.set(category);
    this.form.setValue({ name: category.name, description: category.description ?? '' });
    this.error.set(null);
    this.notice.set(null);
  }

  protected cancelEdit(): void {
    this.editing.set(null);
    this.form.reset();
    this.error.set(null);
    this.notice.set(null);
  }

  protected save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    const request: CategoryRequest = {
      name: value.name.trim(),
      description: value.description.trim() || null,
    };
    const editing = this.editing();
    this.saving.set(true);
    this.error.set(null);
    this.notice.set(null);
    const call = editing
      ? this.api.updateCategory(editing.id, request)
      : this.api.createCategory(request);
    call.subscribe({
      next: (category) => {
        this.categories.update((list) =>
          (editing
            ? list.map((item) => (item.id === category.id ? category : item))
            : [...list, category]
          ).sort((a, b) => a.name.localeCompare(b.name)),
        );
        this.notice.set(`Category "${category.name}" ${editing ? 'updated' : 'created'}.`);
        this.editing.set(null);
        this.form.reset();
        this.saving.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(errorMessage(err));
        this.saving.set(false);
      },
    });
  }

  protected remove(category: CategoryResponse): void {
    if (!confirm(`Delete category "${category.name}"?`)) {
      return;
    }
    if (this.editing()?.id === category.id) {
      this.cancelEdit();
    }
    this.deleting.set(category.id);
    this.error.set(null);
    this.notice.set(null);
    this.api.deleteCategory(category.id).subscribe({
      next: () => {
        this.categories.update((list) => list.filter((item) => item.id !== category.id));
        this.notice.set(`Category "${category.name}" deleted.`);
        this.deleting.set(null);
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(errorMessage(err));
        this.deleting.set(null);
      },
    });
  }

  private load(): void {
    this.api.getCategories().subscribe({
      next: (cats) => {
        this.categories.set([...cats].sort((a, b) => a.name.localeCompare(b.name)));
        this.loading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.error.set(errorMessage(err));
        this.loading.set(false);
      },
    });
  }
}
