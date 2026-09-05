import { Pipe, PipeTransform } from '@angular/core';

import { formatMoney } from './format';

/** `{{ total | money }}` → "190.000 ₫". */
@Pipe({ name: 'money' })
export class MoneyPipe implements PipeTransform {
  transform(value: number | null | undefined): string {
    return formatMoney(value);
  }
}
