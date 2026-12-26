// the models were trained on these two kinds of data only
export const TYPES = {
  A: { label: 'Appliances', step: 10, unit: 'Wh', minRows: 1009, columns: [] as string[] },
  B: {
    label: 'Household',
    step: 60,
    unit: 'kW',
    minRows: 169,
    columns: ['Global_reactive_power', 'Voltage', 'Sub_metering_1', 'Sub_metering_2', 'Sub_metering_3'],
  },
};

export type TypeCode = keyof typeof TYPES;

export const typeLabel = (code: string) => TYPES[code as TypeCode]?.label ?? code;
