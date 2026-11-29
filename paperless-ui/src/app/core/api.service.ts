import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CategoryRequest,
  CategoryResponse,
  DocumentRequest,
  DocumentResponse,
  ErrorResponse,
  LabelRequest,
  LabelResponse,
} from './models';

const DOCUMENTS = '/api/documents';
const CATEGORIES = '/api/categories';
const LABELS = '/api/labels';

@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  getDocuments(): Observable<DocumentResponse[]> {
    return this.http.get<DocumentResponse[]>(DOCUMENTS);
  }

  searchDocuments(q: string): Observable<DocumentResponse[]> {
    return this.http.get<DocumentResponse[]>(`${DOCUMENTS}/search`, { params: { q } });
  }

  getDocument(id: number): Observable<DocumentResponse> {
    return this.http.get<DocumentResponse>(`${DOCUMENTS}/${id}`);
  }

  createDocument(request: DocumentRequest): Observable<DocumentResponse> {
    return this.http.post<DocumentResponse>(DOCUMENTS, request);
  }

  uploadDocument(request: DocumentRequest, file: File): Observable<DocumentResponse> {
    const body = new FormData();
    body.append('file', file);
    body.append('title', request.title);
    if (request.description) body.append('description', request.description);
    if (request.categoryId !== null) body.append('categoryId', String(request.categoryId));
    for (const label of request.labels) body.append('labels', label);
    return this.http.post<DocumentResponse>(DOCUMENTS + '/upload', body);
  }

  updateDocument(id: number, request: DocumentRequest): Observable<DocumentResponse> {
    return this.http.put<DocumentResponse>(`${DOCUMENTS}/${id}`, request);
  }

  deleteDocument(id: number): Observable<void> {
    return this.http.delete<void>(`${DOCUMENTS}/${id}`);
  }

  getCategories(): Observable<CategoryResponse[]> {
    return this.http.get<CategoryResponse[]>(CATEGORIES);
  }

  createCategory(request: CategoryRequest): Observable<CategoryResponse> {
    return this.http.post<CategoryResponse>(CATEGORIES, request);
  }

  updateCategory(id: number, request: CategoryRequest): Observable<CategoryResponse> {
    return this.http.put<CategoryResponse>(`${CATEGORIES}/${id}`, request);
  }

  deleteCategory(id: number): Observable<void> {
    return this.http.delete<void>(`${CATEGORIES}/${id}`);
  }

  getLabels(): Observable<LabelResponse[]> {
    return this.http.get<LabelResponse[]>(LABELS);
  }

  createLabel(request: LabelRequest): Observable<LabelResponse> {
    return this.http.post<LabelResponse>(LABELS, request);
  }

  updateLabel(id: number, request: LabelRequest): Observable<LabelResponse> {
    return this.http.put<LabelResponse>(`${LABELS}/${id}`, request);
  }

  deleteLabel(id: number): Observable<void> {
    return this.http.delete<void>(`${LABELS}/${id}`);
  }
}

export function errorMessage(error: HttpErrorResponse): string {
  const body = error.error as Partial<ErrorResponse> | null;
  if (body?.message) {
    return `${error.status} ${body.error ?? ''}: ${body.message}`;
  }
  if (error.status === 0) {
    return 'Server not reachable.';
  }
  return `${error.status} ${error.statusText}`;
}
