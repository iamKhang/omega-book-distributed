import { Pipe, PipeTransform } from '@angular/core';

import { DateStyle, formatDate } from './format';

/** `{{ bill.createdAt | viDate: 'datetime' }}` → "22/12/2026 08:30". */
@Pipe({ name: 'viDate' })
export class ViDatePipe implements PipeTransform {
  transform(value: string | Date | null | undefined, style: DateStyle = 'date'): string {
    return formatDate(value, style);
  }
}
